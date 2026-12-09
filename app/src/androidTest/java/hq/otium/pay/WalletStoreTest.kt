package hq.otium.pay

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Real SharedPreferences: the card and its server survive a fresh store instance. */
@RunWith(AndroidJUnit4::class)
class WalletStoreTest {
	private val context = InstrumentationRegistry.getInstrumentation().targetContext
	private val prefs = context.getSharedPreferences("wallet-store-test", Context.MODE_PRIVATE).apply { edit().clear().commit() }

	@Test
	fun cardAndServerRoundTrip() {
		// Arrange
		val card = CardData("4761739001010010", "01", "2912", "otium-hmac", null)

		// Act
		WalletStore(prefs).saveCard(card, "https://pay.example.org")
		val reopened = WalletStore(prefs)

		// Assert
		assertEquals(card, reopened.card())
		assertEquals("https://pay.example.org", reopened.serverUrl())
	}
}
