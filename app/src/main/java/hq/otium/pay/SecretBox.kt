package hq.otium.pay

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Encrypts small secrets (MK_AC, owner token) for storage. AES-GCM, output is Base64 of IV || ciphertext.
 */
class SecretBox(private val key: SecretKey) {
	fun seal(plaintext: String): String {
		// Reason: Android Keystore keys refuse caller-supplied IVs, so the cipher picks one
		val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key) }
		return Base64.getEncoder().encodeToString(cipher.iv + cipher.doFinal(plaintext.toByteArray()))
	}

	fun open(sealed: String): String {
		val bytes = Base64.getDecoder().decode(sealed)
		val cipher = Cipher.getInstance(TRANSFORMATION).apply {
			init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, bytes, 0, IV_BYTES))
		}
		return cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES).decodeToString()
	}

	private companion object {
		const val TRANSFORMATION = "AES/GCM/NoPadding"
		const val IV_BYTES = 12
		const val TAG_BITS = 128
	}
}
