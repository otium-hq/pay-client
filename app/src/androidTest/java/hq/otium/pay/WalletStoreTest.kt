package hq.otium.pay

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Android Keystore + SharedPreferences: secrets round-trip and never hit disk in plaintext.
 */
@RunWith(AndroidJUnit4::class)
class WalletStoreTest {
	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val prefs = context.getSharedPreferences("wallet-store-test", Context.MODE_PRIVATE).apply { edit().clear().commit() }

	@Test
	fun cardAndServerRoundTripWithSecretsEncrypted() {
		// Arrange
		val store = WalletStore(prefs, SecretBox(WalletStore.keystoreKey()))
		val card = CardData("4761739001010010", "01", "2912", "visa-cvn18", "2F02C8B0E9CBC7B05B5167F7A1CDE6E5")

		// Act
		store.saveServer("https://pay.example.org", "owner-token")
		store.saveCard(card)

		// Assert
		assertEquals(card, store.card())
		assertEquals(PayServer("https://pay.example.org", "owner-token"), store.server())
		val raw = prefs.all.values.joinToString()
		assertFalse(raw, raw.contains(card.mkAc))
		assertFalse(raw, raw.contains("owner-token"))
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
}
