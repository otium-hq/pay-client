package hq.otium.pay

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.security.keystore.UserNotAuthenticatedException
import android.security.keystore.WrappedKeyEntry
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import javax.crypto.Mac
import javax.crypto.SecretKey

/**
 * The phone's Keystore keys: the wrap key (unwraps pay-server's cryptogram keys), the sign key (signs replenish
 * requests), and one single-use HMAC key per ATC, aliased "atc-<ATC hex>-<not_after epoch s>".
 */
class DeviceKeys(private val keyStore: KeyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }) {
	/** Public halves and attestation chains as sent in POST /cards (DER). */
	class Public(val wrapKey: ByteArray, val wrapChain: List<ByteArray>, val signKey: ByteArray, val signChain: List<ByteArray>)

	private class AtcKey(val alias: String, val atc: Int, val notAfter: Long)

	/** New card: drops every key of the old one, then makes fresh attested wrap and sign keys. */
	fun create(): Public {
		keyStore.aliases().toList().filter { it == WRAP || it == SIGN || it.startsWith(ATC_PREFIX) }.forEach(keyStore::deleteEntry)
		val wrap = generate(
			KeyProperties.KEY_ALGORITHM_RSA,
			KeyGenParameterSpec.Builder(WRAP, KeyProperties.PURPOSE_WRAP_KEY)
				.setDigests(KeyProperties.DIGEST_SHA256)
				.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
				.setBlockModes(KeyProperties.BLOCK_MODE_ECB)
				.setKeySize(2048),
		)
		// Reason: no user auth, so replenish can run in the background after a tap
		val sign = generate(
			KeyProperties.KEY_ALGORITHM_EC,
			KeyGenParameterSpec.Builder(SIGN, KeyProperties.PURPOSE_SIGN)
				.setDigests(KeyProperties.DIGEST_SHA256)
				.setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1")),
		)
		return Public(wrap.public.encoded, chain(WRAP), sign.public.encoded, chain(SIGN))
	}

	fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
		initSign(keyStore.getKey(SIGN, null) as PrivateKey)
		update(data)
		sign()
	}

	/** Imports pay-server's SecureKeyWrapper; the key material never enters this process. */
	fun import(key: IssuedKey) {
		// Reason: the framework reads the unwrap's OAEP digest from a KeyGenParameterSpec
		val unwrap = KeyGenParameterSpec.Builder(WRAP, KeyProperties.PURPOSE_WRAP_KEY).setDigests(KeyProperties.DIGEST_SHA256).build()
		val alias = "$ATC_PREFIX%04X-%d".format(key.atc, key.notAfter.epochSecond)
		keyStore.setEntry(alias, WrappedKeyEntry(key.wrapped, WRAP, "RSA/ECB/OAEPPadding", unwrap), null)
	}

	/** ATCs with an unexpired key, lowest first; expired keys are deleted. */
	fun held(now: Instant): List<Int> {
		val (live, expired) = atcKeys().partition { it.notAfter > now.epochSecond }
		expired.forEach { keyStore.deleteEntry(it.alias) }
		return live.map { it.atc }.sorted()
	}

	/** Signs a tap with its ATC's key, then deletes it; null if there's no unexpired key or the user hasn't unlocked. */
	fun signer(now: Instant) = CryptogramSigner { atc, input ->
		val key = atcKeys().firstOrNull { it.atc == atc && it.notAfter > now.epochSecond } ?: return@CryptogramSigner null
		val mac = try {
			Mac.getInstance("HmacSHA256").apply { init(keyStore.getKey(key.alias, null) as SecretKey) }
		} catch (locked: UserNotAuthenticatedException) {
			return@CryptogramSigner null // Reason: the key stays for the next tap after an unlock
		}
		mac.doFinal(input).copyOf(8).also { keyStore.deleteEntry(key.alias) }
	}

	private fun atcKeys(): List<AtcKey> = keyStore.aliases().toList().filter { it.startsWith(ATC_PREFIX) }.map {
		val (atc, notAfter) = it.removePrefix(ATC_PREFIX).split("-")
		AtcKey(it, atc.toInt(16), notAfter.toLong())
	}

	private fun generate(algorithm: String, spec: KeyGenParameterSpec.Builder): KeyPair =
		KeyPairGenerator.getInstance(algorithm, "AndroidKeyStore").apply { initialize(spec.setAttestationChallenge(CHALLENGE).build()) }.generateKeyPair()

	private fun chain(alias: String): List<ByteArray> = keyStore.getCertificateChain(alias).map { it.encoded }

	private companion object {
		const val WRAP = "otium-wrap"
		const val SIGN = "otium-sign"
		const val ATC_PREFIX = "atc-"
		// Reason: lab-only constant challenge (contract 1); a pay-server nonce replaces it before a real issuer
		val CHALLENGE = "otium-pay-card-setup".toByteArray()
	}
}
