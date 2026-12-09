package hq.otium.pay

import com.sun.net.httpserver.HttpServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import java.util.Base64

class PayServerClientTest {
	private val token = "test-owner-token"
	private val card = """{"pan":"4761739001010010","psn":"01","expiry":"2912","profile":"otium-hmac"}"""
	private val signKey = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
	private val publics = DeviceKeys.Public(byteArrayOf(1, 2), listOf(byteArrayOf(3)), signKey.public.encoded, listOf(byteArrayOf(4)))
	private var setupRequest: JSONObject? = null

	// Fake pay-server: contract 1 needs the bearer token, contract 1b a valid ECDSA signature by sign_key
	private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
		createContext("/cards") { exchange ->
			val body = exchange.requestBody.readBytes().decodeToString()
			val path = exchange.requestURI.path
			val (status, response) = if (path == "/cards") {
				setupRequest = JSONObject(body)
				if (exchange.requestHeaders.getFirst("Authorization") == "Bearer $token") 201 to card else 401 to ""
			} else {
				val timestamp = exchange.requestHeaders.getFirst("X-Otium-Timestamp")
				val signature = Base64.getDecoder().decode(exchange.requestHeaders.getFirst("X-Otium-Signature"))
				val valid = timestamp == "1796840000" && Signature.getInstance("SHA256withECDSA").run {
					initVerify(signKey.public)
					update("POST|$path|$timestamp|$body".toByteArray())
					verify(signature)
				}
				if (valid) 200 to """{"keys":[{"atc":"0012","wrapped_key":"AQID","not_after":"2026-12-10T12:00:00Z"}]}""" else 401 to ""
			}
			exchange.sendResponseHeaders(status, if (response.isEmpty()) -1 else response.length.toLong())
			exchange.responseBody.use { it.write(response.toByteArray()) }
		}
		start()
	}
	private val client = PayServerClient("http://127.0.0.1:${server.address.port}")

	private fun signer(key: java.security.PrivateKey) = { data: ByteArray ->
		Signature.getInstance("SHA256withECDSA").run { initSign(key); update(data); sign() }
	}

	@After
	fun stop() = server.stop(0)

	@Test
	fun createsCardForThePhonesKeys() {
		// Act
		val issued = client.createCard(token, publics)

		// Assert
		assertEquals(CardData.fromJson(card), issued)
		assertEquals("AQI=", setupRequest!!.getString("wrap_key"))
		assertEquals("Aw==", setupRequest!!.getJSONArray("attestation_chain").getString(0))
		assertEquals(Base64.getEncoder().encodeToString(signKey.public.encoded), setupRequest!!.getString("sign_key"))
		assertEquals("BA==", setupRequest!!.getJSONArray("sign_attestation_chain").getString(0))
	}

	@Test
	fun wrongTokenFails() {
		// Act + Assert
		assertThrows(IOException::class.java) { client.createCard("wrong", publics) }
	}

	@Test
	fun replenishesWithSignedRequest() {
		// Act
		val keys = client.replenish("4761739001010010", signer(signKey.private), Instant.ofEpochSecond(1796840000))

		// Assert
		assertEquals(1, keys.size)
		assertEquals(0x12, keys[0].atc)
		assertArrayEquals(byteArrayOf(1, 2, 3), keys[0].wrapped)
		assertEquals(Instant.parse("2026-12-10T12:00:00Z"), keys[0].notAfter)
	}

	@Test
	fun badSignatureFails() {
		// Arrange
		val other = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()

		// Act + Assert
		assertThrows(IOException::class.java) { client.replenish("4761739001010010", signer(other.private), Instant.ofEpochSecond(1796840000)) }
	}
}
