package hq.otium.pay

import com.sun.net.httpserver.HttpServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.io.IOException
import java.net.InetSocketAddress

class PayServerClientTest {
	private val token = "test-owner-token"
	private val body = """{"pan":"4761739001010010","psn":"01","expiry":"2912","profile":"visa-cvn18","mk_ac":"2F02C8B0E9CBC7B05B5167F7A1CDE6E5"}"""

	// Fake pay-server: POST /cards answers 201 for the right bearer token, 401 otherwise
	private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
		createContext("/cards") { exchange ->
			val authorised = exchange.requestMethod == "POST" && exchange.requestHeaders.getFirst("Authorization") == "Bearer $token"
			val response = if (authorised) body.toByteArray() else ByteArray(0)
			exchange.sendResponseHeaders(if (authorised) 201 else 401, if (authorised) response.size.toLong() else -1)
			exchange.responseBody.use { it.write(response) }
		}
		start()
	}
	private val baseUrl = "http://127.0.0.1:${server.address.port}"

	@After
	fun stop() = server.stop(0)

	@Test
	fun createsCard() {
		// Arrange
		val client = PayServerClient(baseUrl, token)

		// Act
		val card = client.createCard()

		// Assert
		assertEquals(CardData.fromJson(body), card)
	}

	@Test
	fun wrongTokenFails() {
		// Arrange
		val client = PayServerClient(baseUrl, "wrong")

		// Act + Assert
		assertThrows(IOException::class.java) { client.createCard() }
	}
}
