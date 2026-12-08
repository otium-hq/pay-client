package hq.otium.pay

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Android Keystore + SharedPreferences: MK_AC round-trips and never hits disk in plaintext.
 */
@RunWith(AndroidJUnit4::class)
class WalletStoreTest {
	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val prefs = context.getSharedPreferences("wallet-store-test", Context.MODE_PRIVATE).apply { edit().clear().commit() }

	@Test
	fun cardRoundTripsWithMkAcEncrypted() {
		// Arrange
		val store = WalletStore(prefs, SecretBox(WalletStore.keystoreKey()))
		val card = CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5")

		// Act
		store.saveCard(card)

		// Assert
		assertEquals(card, store.card())
		val raw = prefs.all.values.joinToString()
		assertFalse(raw, raw.contains(card.mkAc))
	}

	@Test
	fun atcPersistsAndResetsForNewCard() {
		// Arrange
		val store = WalletStore(prefs, SecretBox(WalletStore.keystoreKey()))
		val card = CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5")
		store.saveCard(card)

		// Act
		store.saveAtc(42)
		val saved = store.atc()
		store.saveCard(card.copy(pan = "4761739001010028"))

		// Assert
		assertEquals(42, saved)
		assertEquals(0, store.atc())
	}

	@Test
	fun undecryptableSecretsReadAsNoCardAndAreWiped() {
		// Arrange: prefs sealed under a key this install doesn't have, like a forced device-to-device migration
		val foreignKey = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
		WalletStore(prefs, SecretBox(foreignKey)).apply {
			saveCard(CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5"))
		}
		val store = WalletStore(prefs, SecretBox(WalletStore.keystoreKey()))

		// Act
		val card = store.card()

		// Assert: the app shows "No card"; nothing stale left behind
		assertNull(card)
		assertTrue(prefs.all.toString(), prefs.all.isEmpty())
	}
}
