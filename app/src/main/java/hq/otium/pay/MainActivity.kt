package hq.otium.pay

import android.app.Activity
import android.app.role.RoleManager
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * Setup screen: asks for the Wallet role (Android 15+), takes the pay-server URL and owner token, and fetches the card.
 */
class MainActivity : Activity() {
	private val roleManager by lazy { getSystemService(RoleManager::class.java) }
	private val store by lazy { WalletStore.open(this) }
	private val roleStatus by lazy { TextView(this) }
	private val cardStatus by lazy { TextView(this) }
	private val url by lazy { EditText(this).apply { hint = "pay-server URL (https://…)"; inputType = InputType.TYPE_TEXT_VARIATION_URI } }
	private val token by lazy {
		EditText(this).apply { hint = "Owner token"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD }
	}

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		store.server()?.let { url.setText(it.url); token.setText(it.token) }
		val setup = Button(this).apply { text = "Set up card"; setOnClickListener { setUpCard() } }
		setContentView(LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(48, 96, 48, 48)
			listOf(roleStatus, url, token, setup, cardStatus).forEach(::addView)
		})
		if (!roleManager.isRoleHeld(RoleManager.ROLE_WALLET)) {
			startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_WALLET), REQUEST_WALLET_ROLE)
		}
	}

	override fun onResume() {
		super.onResume()
		roleStatus.text = "Wallet role held: ${roleManager.isRoleHeld(RoleManager.ROLE_WALLET)}"
		showCard(store.card())
	}

	private fun setUpCard() {
		val server = PayServer(url.text.toString().trim(), token.text.toString().trim())
		cardStatus.text = "Fetching card…"
		thread {
			val result = runCatching {
				require(server.url.startsWith("https://")) { "URL must be https" }
				store.saveServer(server.url, server.token)
				PayServerClient(server.url, server.token).createCard().also {
					store.saveCard(it)
					PaymentService.current = null // next tap personalises the new card
				}
			}
			runOnUiThread { result.fold(::showCard) { cardStatus.text = "Card setup failed: ${it.message}" } }
		}
	}

	private fun showCard(card: CardData?) {
		cardStatus.text = card?.let { "Card •••• ${it.pan.takeLast(4)}, expires ${it.expiry.takeLast(2)}/${it.expiry.take(2)}" } ?: "No card"
	}

	companion object {
		private const val REQUEST_WALLET_ROLE = 1
	}
}
