package hq.otium.pay

import android.app.Activity
import android.app.role.RoleManager
import android.os.Bundle
import android.widget.TextView

/**
 * Asks to become the Wallet role holder (Android 15+), which routes payment AIDs to PaymentService.
 */
class MainActivity : Activity() {
	private val roleManager by lazy { getSystemService(RoleManager::class.java) }
	private val status by lazy { TextView(this).apply { setPadding(48, 48, 48, 48) } }

	override fun onCreate(savedInstanceState: Bundle?) {
		super.onCreate(savedInstanceState)
		setContentView(status)
		if (!roleManager.isRoleHeld(RoleManager.ROLE_WALLET)) {
			startActivityForResult(roleManager.createRequestRoleIntent(RoleManager.ROLE_WALLET), REQUEST_WALLET_ROLE)
		}
	}

	override fun onResume() {
		super.onResume()
		status.text = "Wallet role held: ${roleManager.isRoleHeld(RoleManager.ROLE_WALLET)}"
	}

	companion object {
		private const val REQUEST_WALLET_ROLE = 1
	}
}
