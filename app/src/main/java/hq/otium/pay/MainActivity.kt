package hq.otium.pay

import android.app.Activity
import android.app.role.RoleManager
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Status screen: asks for the Wallet role (Android 15+) and shows the stored card. Cards are set up from the laptop (CardSetupTest).
 */
class MainActivity : Activity() {
	private val roleManager by lazy { getSystemService(RoleManager::class.java) }
	private val roleStatus by lazy { TextView(this) }
	private val cardStatus by lazy { TextView(this) }

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(LinearLayout(this).apply {
			orientation = LinearLayout.VERTICAL
			setPadding(48, 96, 48, 48)
			listOf(roleStatus, cardStatus).forEach(::addView)
		})
		if (!roleManager.isRoleHeld(RoleManager.ROLE_WALLET)) {
			startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_WALLET), REQUEST_WALLET_ROLE)
		}
	}

	override fun onResume() {
		super.onResume()
		roleStatus.text = "Wallet role held: ${roleManager.isRoleHeld(RoleManager.ROLE_WALLET)}"
		val card = WalletStore.open(this).card()
		val keys = DeviceKeys().held(java.time.Instant.now()).size
		cardStatus.text = card?.let { "Card •••• ${it.pan.takeLast(4)}, expires ${it.expiry.takeLast(2)}/${it.expiry.take(2)}\n$keys taps ready. Unlock, then tap." }
			?: "No card. Set up from the laptop."
	}

	companion object {
		private const val REQUEST_WALLET_ROLE = 1
	}
}
