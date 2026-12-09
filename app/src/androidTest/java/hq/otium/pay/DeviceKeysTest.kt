package hq.otium.pay

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.Instant

/** DeviceKeys on real Keystore, fed by WrappedKeyServer (pay-server's reference for contract 1b). */
@RunWith(AndroidJUnit4::class)
class DeviceKeysTest {
	private fun hex(s: String): ByteArray = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
	private val vector = JSONObject(InstrumentationRegistry.getInstrumentation().context.assets.open("otium-hmac-vector.json").bufferedReader().readText())
	private val input = vector.getJSONArray("data_objects").let { a -> hex((0 until a.length()).joinToString("") { a.getJSONArray(it).getString(1) }) }
	private val now = Instant.parse("2026-12-09T12:00:00Z")
	private val keys = DeviceKeys()

	private fun issue(publics: DeviceKeys.Public, atc: Int, notAfter: Instant): IssuedKey {
		val wrapKey = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(publics.wrapKey))
		val wrapped = WrappedKeyServer.wrap(wrapKey, hex(vector.getString("hmac_key")), ByteArray(32) { 7 }, ByteArray(12) { 9 }, WrappedKeyServer.keyDescription(null))
		return IssuedKey(atc, wrapped, notAfter)
	}

	@Test
	fun createdKeysAreAttestedAndSignRequests() {
		// Act
		val publics = keys.create()
		val signature = keys.sign("POST|/cards/x/keys|1|{}".toByteArray())

		// Assert
		assertTrue(publics.wrapChain.size > 1)
		assertTrue(publics.signChain.size > 1)
		val signKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(publics.signKey))
		assertTrue(Signature.getInstance("SHA256withECDSA").run { initVerify(signKey); update("POST|/cards/x/keys|1|{}".toByteArray()); verify(signature) })
	}

	@Test
	fun importedKeySignsItsAtcOnce() {
		// Arrange
		val publics = keys.create()
		keys.import(issue(publics, 0x12, now.plusSeconds(3600)))

		// Act
		val held = keys.held(now)
		val first = keys.signer(now).sign(0x12, input)

		// Assert
		assertEquals(listOf(0x12), held)
		assertEquals(vector.getString("expected_9F26"), first!!.hex())
		assertEquals(emptyList<Int>(), keys.held(now))
		assertNull(keys.signer(now).sign(0x12, input))
	}

	@Test
	fun expiredKeyIsNotUsedAndIsDropped() {
		// Arrange
		val publics = keys.create()
		keys.import(issue(publics, 0x13, now.minusSeconds(1)))

		// Act
		val cryptogram = keys.signer(now).sign(0x13, input)

		// Assert
		assertNull(cryptogram)
		assertEquals(emptyList<Int>(), keys.held(now))
	}

	@Test
	fun newCardDropsOldKeys() {
		// Arrange
		keys.import(issue(keys.create(), 0x14, now.plusSeconds(3600)))

		// Act
		keys.create()

		// Assert
		assertEquals(emptyList<Int>(), keys.held(now))
	}
}
