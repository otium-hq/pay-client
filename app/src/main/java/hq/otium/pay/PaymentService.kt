package hq.otium.pay

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.util.Log
import emvcardsimulator.api.EmvCard
import java.time.Instant
import kotlin.concurrent.thread

/**
 * NFC entry point for payment AIDs. Logs every APDU (tag "OtiumPay") so routing can be checked with logcat.
 */
class PaymentService : HostApduService() {
	override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
		val response = card()?.process(commandApdu) ?: SW_FILE_NOT_FOUND
		Log.i(TAG, "C-APDU ${commandApdu.toHex()} -> R-APDU ${response.toHex()}")
		return response
	}

	override fun onDeactivated(reason: Int) {
		Log.i(TAG, "deactivated, reason $reason")
		// Reason: each tap used up one key, so the next tap re-personalises at the next held key's ATC
		current = null
		thread { runCatching { Wallet.open(this).replenish(Instant.now()) }.onFailure { Log.w(TAG, "replenish failed", it) } }
	}

	// Personalised per tap (the first APDU pays for it) at ATC = next held key - 1, so GPO lands on that key
	private fun card(): HceCard? = current ?: run {
		val data = WalletStore.open(this).card() ?: return null
		val keys = DeviceKeys()
		val now = Instant.now()
		val next = keys.held(now).firstOrNull() ?: 1
		HceCard(EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
			CardPersonaliser.personalise(this, data, next - 1)
			reset()
		}, keys.signer(now)).also { current = it }
	}

	private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }

	companion object {
		private const val TAG = "OtiumPay"
		private val SW_FILE_NOT_FOUND = byteArrayOf(0x6A, 0x82.toByte())

		/** Card shared with MainActivity (same process), which clears it after a new card setup. */
		@Volatile
		var current: HceCard? = null
	}
}
