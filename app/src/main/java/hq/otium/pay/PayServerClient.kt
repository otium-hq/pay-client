package hq.otium.pay

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * pay-server API, authenticated with the owner's bearer token. Blocking: call off the main thread.
 */
class PayServerClient(private val baseUrl: String, private val token: String) {
	/** POST /cards: issue a card for this phone. */
	fun createCard(): CardData {
		val connection = URL("${baseUrl.trimEnd('/')}/cards").openConnection() as HttpURLConnection
		try {
			connection.requestMethod = "POST"
			connection.setRequestProperty("Authorization", "Bearer $token")
			connection.doOutput = true
			connection.outputStream.close() // empty body
			val status = connection.responseCode
			if (status != HttpURLConnection.HTTP_CREATED) throw IOException("POST /cards: HTTP $status")
			return CardData.fromJson(connection.inputStream.use { it.readBytes().decodeToString() })
		} finally {
			connection.disconnect()
		}
	}
}
