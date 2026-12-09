package hq.otium.pay

import java.math.BigInteger
import java.security.PublicKey
import java.security.spec.MGF1ParameterSpec
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.OAEPParameterSpec
import javax.crypto.spec.PSource
import javax.crypto.spec.SecretKeySpec

/**
 * Reference for pay-server's side of contract 1b: wraps one per-ATC HMAC key into a Keystore SecureKeyWrapper.
 * SecureKeyWrapper ::= SEQUENCE { version 0, encryptedTransportKey, iv, KeyDescription, encryptedKey, tag }
 * KeyDescription ::= SEQUENCE { keyFormat RAW(3), AuthorizationList }; the AAD of the GCM step is DER(KeyDescription).
 */
object WrappedKeyServer {
	val OAEP = OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT)

	/** KeyMint authorization list for a single-use HMAC-SHA256 key; authTimeout null means no user auth. */
	fun keyDescription(authTimeoutSeconds: Int?): ByteArray {
		val auth = if (authTimeoutSeconds == null) {
			listOf(explicit(503, byteArrayOf(0x05, 0x00))) // NO_AUTH_REQUIRED
		} else {
			listOf(explicit(504, int(3)), explicit(505, int(authTimeoutSeconds.toLong()))) // USER_AUTH_TYPE password|fingerprint, AUTH_TIMEOUT
		}
		val list = listOf(
			explicit(1, set(int(2))), // PURPOSE: SIGN
			explicit(2, int(128)), // ALGORITHM: HMAC
			explicit(3, int(256)), // KEY_SIZE
			explicit(5, set(int(4))), // DIGEST: SHA_2_256
			explicit(8, int(256)), // MIN_MAC_LENGTH
			explicit(405, int(1)), // USAGE_COUNT_LIMIT
		) + auth
		return seq(int(3), seq(*list.toTypedArray()))
	}

	/** The deterministic AES-GCM half of the envelope: encryptedKey || tag under the transport key. */
	fun sealKey(hmacKey: ByteArray, transportKey: ByteArray, iv: ByteArray, keyDescription: ByteArray): ByteArray =
		Cipher.getInstance("AES/GCM/NoPadding").run {
			// Reason: the framework's masking key is all zeros, so the transport key is used as-is
			init(Cipher.ENCRYPT_MODE, SecretKeySpec(transportKey, "AES"), GCMParameterSpec(128, iv))
			updateAAD(keyDescription)
			doFinal(hmacKey)
		}

	fun wrap(wrapKey: PublicKey, hmacKey: ByteArray, transportKey: ByteArray, iv: ByteArray, keyDescription: ByteArray): ByteArray {
		val sealed = sealKey(hmacKey, transportKey, iv, keyDescription)
		val encryptedTransportKey = Cipher.getInstance("RSA/ECB/OAEPPadding").run {
			init(Cipher.ENCRYPT_MODE, wrapKey, OAEP)
			doFinal(transportKey)
		}
		return seq(int(0), octets(encryptedTransportKey), octets(iv), keyDescription, octets(sealed.copyOf(sealed.size - 16)), octets(sealed.copyOfRange(sealed.size - 16, sealed.size)))
	}

	private fun tlv(tag: ByteArray, value: ByteArray): ByteArray {
		val n = value.size
		val length = when {
			n < 0x80 -> byteArrayOf(n.toByte())
			n < 0x100 -> byteArrayOf(0x81.toByte(), n.toByte())
			else -> byteArrayOf(0x82.toByte(), (n shr 8).toByte(), n.toByte())
		}
		return tag + length + value
	}

	private fun seq(vararg items: ByteArray) = tlv(byteArrayOf(0x30), items.fold(ByteArray(0), ByteArray::plus))

	private fun set(item: ByteArray) = tlv(byteArrayOf(0x31), item)

	private fun int(v: Long) = tlv(byteArrayOf(0x02), BigInteger.valueOf(v).toByteArray())

	private fun octets(b: ByteArray) = tlv(byteArrayOf(0x04), b)

	/** [n] EXPLICIT: context-specific constructed; tags >= 31 use the high-tag-number form. */
	private fun explicit(n: Int, inner: ByteArray): ByteArray {
		if (n < 31) return tlv(byteArrayOf((0xA0 or n).toByte()), inner)
		val digits = generateSequence(n) { it ushr 7 }.takeWhile { it > 0 }.map { it and 0x7F }.toList().reversed()
		val tag = byteArrayOf(0xBF.toByte()) + digits.mapIndexed { i, d -> (if (i < digits.size - 1) d or 0x80 else d).toByte() }
		return tlv(tag, inner)
	}
}
