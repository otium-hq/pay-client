package hq.otium.pay

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant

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
		// Reason: the token must not cross a network in the clear; http only for a local server over adb reverse (USB)
		require(url!!.startsWith("https://") || url.startsWith("http://localhost:")) { "payServerUrl must be https, or http://localhost over adb reverse" }
		val context = InstrumentationRegistry.getInstrumentation().targetContext

		// Act
		val card = Wallet.open(context).setUp(url, token!!, Instant.now())

		// Assert: the card is stored and the phone holds keys to tap with
		assertEquals(card, WalletStore.open(context).card())
		assertTrue(DeviceKeys().held(Instant.now()).isNotEmpty())
	}
}
