package hq.otium.pay

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Laptop-driven card setup: fetches a card from pay-server and leaves it in the app's store. Skipped without args.
 * Run via ./gradlew :app:cardSetup, which passes payServerUrl (cfg) and payServerToken (env).
 */
@RunWith(AndroidJUnit4::class)
class CardSetupTest {
	@Test
	fun setsUpCardFromPayServer() {
		// Arrange
		val args = InstrumentationRegistry.getArguments()
		val url = args.getString("payServerUrl")
		val token = args.getString("payServerToken")
		assumeTrue("needs payServerUrl and payServerToken", url != null && token != null)
		require(url!!.startsWith("https://")) { "payServerUrl must be https" }
		val store = WalletStore.open(InstrumentationRegistry.getInstrumentation().targetContext)

		// Act
		val card = PayServerClient(url, token!!).createCard()
		store.saveCard(card)

		// Assert
		assertEquals(card, store.card())
	}
}
