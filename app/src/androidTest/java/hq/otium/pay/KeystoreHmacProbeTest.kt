package hq.otium.pay

import android.content.pm.PackageManager
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.security.keystore.WrappedKeyEntry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * Contract 1b/2 on real Keystore: the server-built wrapped HMAC key imports, computes 9F26, and is single-use.
 * The vector in assets/otium-hmac-vector.json is the reference pay-server matches.
 */
@RunWith(AndroidJUnit4::class)
class KeystoreHmacProbeTest {
	private fun hex(s: String): ByteArray = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }
	private val instrumentation = InstrumentationRegistry.getInstrumentation()
	private val vector = JSONObject(instrumentation.context.assets.open("otium-hmac-vector.json").bufferedReader().readText())
	private val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
	private val data = vector.getJSONArray("data_objects").let { a -> (0 until a.length()).joinToString("") { a.getJSONArray(it).getString(1) } }

	/** The phone's wrap key, as sent in POST /cards; the server only ever sees its public half. */
	private fun wrapKey(alias: String, strongBox: Boolean) = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").run {
		initialize(
			KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_WRAP_KEY)
				.setDigests(KeyProperties.DIGEST_SHA256)
				.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
				.setBlockModes(KeyProperties.BLOCK_MODE_ECB)
				.setKeySize(2048)
				.setIsStrongBoxBacked(strongBox)
				.build(),
		)
		KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(generateKeyPair().public.encoded))
	}

	private fun importCryptogramKey(alias: String, authTimeoutSeconds: Int?, strongBox: Boolean = false): SecretKey {
		val wrapAlias = "$alias-wrap"
		val wrapped = WrappedKeyServer.wrap(
			wrapKey(wrapAlias, strongBox),
			hex(vector.getString("hmac_key")),
			hex(vector.getString("transport_key")),
			hex(vector.getString("iv")),
			WrappedKeyServer.keyDescription(authTimeoutSeconds),
		)
		// Reason: the framework reads the unwrap's OAEP digest from a KeyGenParameterSpec, not an OAEPParameterSpec
		val unwrap = KeyGenParameterSpec.Builder(wrapAlias, KeyProperties.PURPOSE_WRAP_KEY).setDigests(KeyProperties.DIGEST_SHA256).build()
		keyStore.setEntry(alias, WrappedKeyEntry(wrapped, wrapAlias, "RSA/ECB/OAEPPadding", unwrap), null)
		return keyStore.getKey(alias, null) as SecretKey
	}

	private fun cryptogram(key: SecretKey): String = Mac.getInstance("HmacSHA256").run {
		init(key)
		doFinal(hex(data)).copyOf(8).hex()
	}

	@Test
	fun envelopeMatchesReferenceVector() {
		// Arrange
		val description = WrappedKeyServer.keyDescription(vector.getInt("auth_timeout_seconds"))

		// Act
		val sealed = WrappedKeyServer.sealKey(hex(vector.getString("hmac_key")), hex(vector.getString("transport_key")), hex(vector.getString("iv")), description)

		// Assert
		assertEquals(vector.getString("key_description_der"), description.hex())
		assertEquals(vector.getString("encrypted_key") + vector.getString("tag"), sealed.hex())
	}

	@Test
	fun wrappedKeyComputesCryptogramOnceInTee() {
		// Arrange
		val key = importCryptogramKey("probe-hmac-tee", authTimeoutSeconds = null)

		// Act
		val first = cryptogram(key)

		// Assert: USAGE_COUNT_LIMIT 1 is enforced, the key is gone after one tap
		assertEquals(vector.getString("expected_9F26"), first)
		assertThrows(Exception::class.java) { cryptogram(keyStore.getKey("probe-hmac-tee", null) as SecretKey? ?: key) }
	}

	@Test
	fun wrappedKeyComputesCryptogramInStrongBox() {
		// Arrange
		assumeTrue(instrumentation.targetContext.packageManager.hasSystemFeature(PackageManager.FEATURE_STRONGBOX_KEYSTORE))
		val key = importCryptogramKey("probe-hmac-sb", authTimeoutSeconds = null, strongBox = true)

		// Act
		val first = cryptogram(key)

		// Assert
		assertEquals(vector.getString("expected_9F26"), first)
	}

	@Test
	fun authBoundKeyRefusesWithoutRecentAuth() {
		// Arrange: needs a secure lock screen; the device fills in the user secure IDs at import
		val key = importCryptogramKey("probe-hmac-auth", authTimeoutSeconds = 60)

		// Act + Assert: no unlock in the last 60 s, so the TEE refuses
		assertThrows(UserNotAuthenticatedException::class.java) { cryptogram(key) }
	}
}
