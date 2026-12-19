package hq.otium.pay

import com.sun.net.httpserver.HttpServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import kotlin.concurrent.thread

class VirtualCardOtiumHmacTest {
	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
	private val gpo = "80A8000023 8321 36004000 000000001000 000000000000 0840 0000000000 0840 261207 00 12345678 00"
	private val token = "loop-owner-token"
	private var replenishes = 0

	// Fake pay-server: issues an otium-hmac card, then two keys per replenish (vector key), wrapped to the card's wrap key
	private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
		var wrapKey: ByteArray? = null
		var nextAtc = 1
		createContext("/cards") { exchange ->
			val body = JSONObject(exchange.requestBody.readBytes().decodeToString())
			val response = if (exchange.requestURI.path == "/cards") {
				check(exchange.requestHeaders.getFirst("Authorization") == "Bearer $token")
				wrapKey = Base64.getDecoder().decode(body.getString("wrap_key"))
				"""{"pan":"4761739001010010","psn":"01","expiry":"2912","profile":"otium-hmac"}"""
			} else {
				replenishes++
				val publicKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(wrapKey))
				val keys = (0 until 2).map {
					val wrapped = WrappedKeyServer.wrap(publicKey, ByteArray(32) { i -> i.toByte() }, ByteArray(32) { 7 }, ByteArray(12) { 9 }, WrappedKeyServer.keyDescription(60))
					JSONObject().put("atc", "%04X".format(nextAtc++)).put("wrapped_key", Base64.getEncoder().encodeToString(wrapped)).put("not_after", "2099-01-01T00:00:00Z")
				}
				JSONObject().put("keys", JSONArray(keys)).toString()
			}
			exchange.sendResponseHeaders(if (exchange.requestURI.path == "/cards") 201 else 200, response.length.toLong())
			exchange.responseBody.use { it.write(response.toByteArray()) }
		}
		start()
	}

	@Test
	fun tapsWithSingleUseKeysAndReplenishesAfterEachTap() {
		// Arrange
		val vpcd = ServerSocket(0).apply { soTimeout = 10_000 }
		val launcher = thread { VirtualCard.serveOtiumHmac("http://127.0.0.1:${server.address.port}", token, "localhost", vpcd.localPort) }
		val socket = vpcd.accept().apply { soTimeout = 10_000 }
		val input = DataInputStream(socket.getInputStream())
		val output = DataOutputStream(socket.getOutputStream())
		fun send(frame: ByteArray) = output.run { writeShort(frame.size); write(frame); flush() }
		fun apdu(command: String): String { send(hex(command)); return ByteArray(input.readUnsignedShort()).also { input.readFully(it) }.hex() }
		fun tap(): String {
			send(byteArrayOf(1)) // POWER_ON
			apdu("00A4040007A000000003101000")
			return apdu(gpo).also { send(byteArrayOf(0)) } // POWER_OFF
		}

		// Act
		val first = tap()
		val second = tap()
		socket.close()
		launcher.join(10_000)
		server.stop(0)

		// Assert: tap 1 uses ATC 1's key (9F26 as in CryptogramHookTest), tap 2 the next ATC; one replenish per tap after setup
		assertTrue(first, first.contains("9F2608D962A23A6853D6F8") && first.contains("9F36020001"))
		assertTrue(second, second.contains("9F36020002") && second.endsWith("9000"))
		assertEquals(3, replenishes)
	}
}
