package hq.otium.pay

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.security.KeyFactory
import java.security.spec.X509EncodedKeySpec
import java.time.Instant

class SoftwareKeysTest {
	private fun hex(s: String): ByteArray = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
	private val vector = JSONObject(javaClass.getResource("/otium-hmac-vector.json")!!.readText())
	private val input = vector.getJSONArray("data_objects").let { a -> hex((0 until a.length()).joinToString("") { a.getJSONArray(it).getString(1) }) }
	private val now = Instant.parse("2026-12-09T12:00:00Z")
	private val keys = SoftwareKeys()

	private fun issue(atc: Int, notAfter: Instant): IssuedKey {
		val wrapKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(keys.public.wrapKey))
		val wrapped = WrappedKeyServer.wrap(wrapKey, hex(vector.getString("hmac_key")), ByteArray(32) { 7 }, ByteArray(12) { 9 }, WrappedKeyServer.keyDescription(60))
		return IssuedKey(atc, wrapped, notAfter)
	}

	@Test
	fun unwrapsServerKeyAndSignsItsAtcOnce() {
		// Arrange
		keys.import(issue(0x12, now.plusSeconds(3600)))

		// Act
		val first = keys.signer(now).sign(0x12, input)

		// Assert
		assertEquals(vector.getString("expected_9F26"), first!!.hex())
		assertNull(keys.signer(now).sign(0x12, input))
		assertEquals(emptyList<Int>(), keys.held(now))
	}

	@Test
	fun expiredKeyIsNotUsed() {
		// Arrange
		keys.import(issue(0x13, now.minusSeconds(1)))

		// Act
		val cryptogram = keys.signer(now).sign(0x13, input)

		// Assert
		assertNull(cryptogram)
	}
}
