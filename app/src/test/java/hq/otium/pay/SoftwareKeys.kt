package hq.otium.pay

import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Test tool: the phone's otium-hmac key handling in software, for the hardware-free loop. Never in the APK.
 * Same contract as DeviceKeys, minus attestation (software keys have none) and the TEE's auth window.
 */
class SoftwareKeys {
	private val wrap = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
	private val signing = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
	private val keys = mutableMapOf<Int, Pair<ByteArray, Instant>>()

	val public = DeviceKeys.Public(wrap.public.encoded, emptyList(), signing.public.encoded, emptyList())

	fun sign(data: ByteArray): ByteArray = Signature.getInstance("SHA256withECDSA").run {
		initSign(signing.private)
		update(data)
		sign()
	}

	fun import(key: IssuedKey) {
		keys[key.atc] = unwrap(key.wrapped) to key.notAfter
	}

	fun held(now: Instant): List<Int> = keys.filterValues { it.second > now }.keys.sorted()

	/** Single use, like USAGE_COUNT_LIMIT 1: the key is dropped whether or not it was still valid. */
	fun signer(now: Instant) = CryptogramSigner { atc, input ->
		val (key, notAfter) = keys.remove(atc) ?: return@CryptogramSigner null
		if (notAfter <= now) return@CryptogramSigner null
		Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(key, "HmacSHA256")); doFinal(input).copyOf(8) }
	}

	/** SecureKeyWrapper ::= SEQUENCE { version, encryptedTransportKey, iv, KeyDescription, encryptedKey, tag }. */
	private fun unwrap(der: ByteArray): ByteArray {
		val outer = Tlv.parse(der).single()
		val items = Tlv.parse(der, outer.offset, outer.offset + outer.length)
		fun value(i: Int) = der.copyOfRange(items[i].offset, items[i].offset + items[i].length)
		// Reason: the GCM AAD is the whole DER KeyDescription, header included, which starts where the IV ends
		val keyDescription = der.copyOfRange(items[2].offset + items[2].length, items[3].offset + items[3].length)
		val transportKey = Cipher.getInstance("RSA/ECB/OAEPPadding").run {
			init(Cipher.DECRYPT_MODE, wrap.private, WrappedKeyServer.OAEP)
			doFinal(value(1))
		}
		return Cipher.getInstance("AES/GCM/NoPadding").run {
			init(Cipher.DECRYPT_MODE, SecretKeySpec(transportKey, "AES"), GCMParameterSpec(128, value(2)))
			updateAAD(keyDescription)
			doFinal(value(4) + value(5))
		}
	}
}
