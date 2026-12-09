package hq.otium.pay

import android.content.Context
import android.content.SharedPreferences

/**
 * Persists the issued card and its pay-server URL. Nothing secret: cryptogram keys live only in Keystore (DeviceKeys).
 */
class WalletStore(private val prefs: SharedPreferences) {
	fun saveCard(card: CardData, serverUrl: String) {
		prefs.edit()
			.clear()
			.putString("card_pan", card.pan)
			.putString("card_psn", card.psn)
			.putString("card_expiry", card.expiry)
			.putString("card_profile", card.profile)
			.putString("server_url", serverUrl)
			.commit() // Reason: card setup runs under instrumentation, which kills the process before apply() reaches disk
	}

	fun card(): CardData? {
		val pan = prefs.getString("card_pan", null) ?: return null
		return CardData(pan, prefs.getString("card_psn", null)!!, prefs.getString("card_expiry", null)!!, prefs.getString("card_profile", null)!!, null)
	}

	fun serverUrl(): String? = prefs.getString("server_url", null)

	companion object {
		fun open(context: Context): WalletStore = WalletStore(context.getSharedPreferences("wallet", Context.MODE_PRIVATE))
	}
}
