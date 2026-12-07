package hq.otium.pay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import javax.crypto.KeyGenerator

class SecretBoxTest {
	// On the phone the key lives in Android Keystore; a plain AES key stands in on the JVM
	private val box = SecretBox(KeyGenerator.getInstance("AES").apply { init(256) }.generateKey())

	@Test
	fun sealedSecretOpensToPlaintext() {
		// Arrange
		val mkAc = "2F02C8B0E9CBC7B05B5167F7A1CDE6E5"

		// Act
		val sealed = box.seal(mkAc)

		// Assert
		assertFalse(sealed.contains(mkAc))
		assertEquals(mkAc, box.open(sealed))
	}
}
