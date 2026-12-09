package hq.otium.pay

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.util.Base64

/** A single-use cryptogram key from contract 1b: a Keystore SecureKeyWrapper for one ATC. */
class IssuedKey(val atc: Int, val wrapped: ByteArray, val notAfter: Instant)

/**
 * pay-server API (research/otium-pay.md contracts 1 and 1b). Blocking: call off the main thread.
 */
class PayServerClient(private val baseUrl: String) {
	private val base64 = Base64.getEncoder()

	/** POST /cards with the owner token: issue a card bound to this phone's attested keys. */
	fun createCard(token: String, keys: DeviceKeys.Public): CardData {
		val body = JSONObject()
			.put("wrap_key", base64.encodeToString(keys.wrapKey))
			.put("attestation_chain", JSONArray(keys.wrapChain.map(base64::encodeToString)))
			.put("sign_key", base64.encodeToString(keys.signKey))
			.put("sign_attestation_chain", JSONArray(keys.signChain.map(base64::encodeToString)))
		return CardData.fromJson(post("/cards", body.toString(), HttpURLConnection.HTTP_CREATED, mapOf("Authorization" to "Bearer $token")))
	}

	/** POST /cards/{pan}/keys signed by sign_key: top the phone up to its key allowance. */
	fun replenish(pan: String, sign: (ByteArray) -> ByteArray, now: Instant): List<IssuedKey> {
		val path = "/cards/$pan/keys"
		val body = "{}"
		val timestamp = now.epochSecond.toString()
		val signature = sign("POST|$path|$timestamp|$body".toByteArray())
		val headers = mapOf("X-Otium-Timestamp" to timestamp, "X-Otium-Signature" to base64.encodeToString(signature))
		val keys = JSONObject(post(path, body, HttpURLConnection.HTTP_OK, headers)).getJSONArray("keys")
		return (0 until keys.length()).map { keys.getJSONObject(it) }.map {
			IssuedKey(it.getString("atc").toInt(16), Base64.getDecoder().decode(it.getString("wrapped_key")), Instant.parse(it.getString("not_after")))
		}
	}

	private fun post(path: String, body: String, expected: Int, headers: Map<String, String>): String {
		val connection = URL(baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
		try {
			connection.requestMethod = "POST"
			headers.forEach(connection::setRequestProperty)
			connection.setRequestProperty("Content-Type", "application/json")
			connection.doOutput = true
			connection.outputStream.use { it.write(body.toByteArray()) }
			val status = connection.responseCode
			if (status != expected) throw IOException("POST $path: HTTP $status")
			return connection.inputStream.use { it.readBytes().decodeToString() }
		} finally {
			connection.disconnect()
		}
	}
}
