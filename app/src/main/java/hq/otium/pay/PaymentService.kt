package hq.otium.pay

import android.nfc.cardemulation.HostApduService
import android.os.Bundle
import android.util.Log
import emvcardsimulator.api.ApduScript
import emvcardsimulator.api.EmvCard

/**
 * NFC entry point for payment AIDs. Logs every APDU (tag "OtiumPay") so routing can be checked with logcat.
 */
class PaymentService : HostApduService() {
	private val card by lazy {
		// Placeholder personalisation until card setup from pay-server exists
		HceCard(EmvCard(EmvCard.PROTOCOL_CONTACTLESS).apply {
			personalize(ApduScript.bundled("card_setup_ppse_apdus.yaml"))
			personalize(ApduScript.bundled("card_setup_app_apdus.yaml"))
			reset()
		})
	}

	override fun processCommandApdu(commandApdu: ByteArray, extras: Bundle?): ByteArray {
		val response = card.process(commandApdu)
		Log.i(TAG, "C-APDU ${commandApdu.toHex()} -> R-APDU ${response.toHex()}")
		return response
	}

	override fun onDeactivated(reason: Int) {
		Log.i(TAG, "deactivated, reason $reason")
		card.deactivated()
	}

	private fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }

	companion object {
		private const val TAG = "OtiumPay"
	}
}
