package hq.otium.pay

import com.licel.jcardsim.remote.VSmartCardTCPProtocol
import emvcardsimulator.api.EmvCard
import java.io.File
import java.io.IOException

/**
 * Test tool: serves the personalised card to vsmartcard-vpcd so a PC/SC terminal (emvpt) can tap it without hardware.
 * Args: <card.json (POST /cards body)> [host=localhost] [port=35963]. The ATC is kept in <card.json>.atc across taps and runs.
 */
object VirtualCard {
	// Reason: PC/SC pseudo-ATR for an ISO 14443-4 card without historical bytes, what a contactless reader reports
	private val ATR = byteArrayOf(0x3B, 0x80.toByte(), 0x80.toByte(), 0x01, 0x01)

	fun serve(cardJson: File, host: String, port: Int) {
		val atcFile = File(cardJson.path + ".atc")
		val emv = EmvCard(EmvCard.PROTOCOL_CONTACTLESS)
		val atc = if (atcFile.exists()) atcFile.readText().toInt() else 0
		CardPersonaliser.personalise(emv, CardData.fromJson(cardJson.readText()), atc)
		emv.reset()
		val card = HceCard(emv)
		val vpcd = VSmartCardTCPProtocol().apply { connect(host, port) }
		println("card connected")
		try {
			while (true) when (vpcd.readCommand()) {
				VSmartCardTCPProtocol.APDU -> vpcd.writeData(card.process(vpcd.readData()))
				VSmartCardTCPProtocol.GET_ATR -> vpcd.writeData(ATR)
				// Reason: power off/reset ends a tap, same as the phone leaving the field
				VSmartCardTCPProtocol.POWER_OFF, VSmartCardTCPProtocol.RESET -> card.deactivated()?.let { atcFile.writeText("$it") }
			}
		} catch (closed: IOException) {
			println("vpcd closed: ${closed.message}")
		}
	}
}

fun main(args: Array<String>) {
	VirtualCard.serve(File(args[0]), args.getOrElse(1) { "localhost" }, args.getOrElse(2) { "35963" }.toInt())
}
