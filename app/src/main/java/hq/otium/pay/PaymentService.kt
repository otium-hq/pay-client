package hq.otium.pay

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.util.Log
import emvcardsimulator.api.EmvCard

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
		current?.deactivated()?.let { WalletStore.open(this).saveAtc(it) }
	}

	// Personalised on the first tap after start or card setup (~120 ms), then kept for the process
	private fun card(): HceCard? = current ?: WalletStore.open(this).let { store ->
		val data = store.card() ?: return null
		HceCard(EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
			CardPersonaliser.personalise(this, data, store.atc())
			reset()
		}).also { current = it }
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
