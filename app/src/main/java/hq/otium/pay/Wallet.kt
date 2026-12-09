package hq.otium.pay

import android.content.Context
import java.time.Instant

/** Card setup (contract 1) and key replenish (1b): glue between pay-server, Keystore and the store. Blocking. */
class Wallet(private val store: WalletStore, private val keys: DeviceKeys) {
	fun setUp(serverUrl: String, token: String, now: Instant): CardData {
		val card = PayServerClient(serverUrl).createCard(token, keys.create())
		store.saveCard(card, serverUrl)
		replenish(now)
		return card
	}

	/** Tops the phone up to its key allowance; pay-server decides how many it issues. */
	fun replenish(now: Instant) {
		val card = store.card() ?: return
		PayServerClient(store.serverUrl()!!).replenish(card.pan, keys::sign, now).forEach(keys::import)
	}

	companion object {
		fun open(context: Context) = Wallet(WalletStore.open(context), DeviceKeys())
	}
}
