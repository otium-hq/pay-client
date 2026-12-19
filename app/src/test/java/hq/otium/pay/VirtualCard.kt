package hq.otium.pay

import com.licel.jcardsim.remote.VSmartCardTCPProtocol
import emvcardsimulator.api.EmvCard
import java.io.File
import java.io.IOException
import java.time.Instant

/**
 * Test tool: serves a card to vsmartcard-vpcd so a PC/SC terminal (emvpt) can tap it without hardware.
 * Args: <card.json (visa-cvn18 POST /cards body)> [host=localhost] [port=35963]; the ATC is kept in <card.json>.atc.
 *   or: otium-hmac <pay-server url> [host] [port] with PAY_OWNER_TOKEN set: issues its own card, taps with single-use keys.
 */
object VirtualCard {
	// Reason: PC/SC pseudo-ATR for an ISO 14443-4 card without historical bytes, what a contactless reader reports
	private val ATR = byteArrayOf(0x3B, 0x80.toByte(), 0x80.toByte(), 0x01, 0x01)

	fun serve(cardJson: File, host: String, port: Int) {
		val atcFile = File(cardJson.path + ".atc")
		val atc = if (atcFile.exists()) atcFile.readText().toInt() else 0
		val card = HceCard(personalised(CardData.fromJson(cardJson.readText()), atc))
		serve(host, port, { card }) { card.deactivated()?.let { atcFile.writeText("$it") } }
	}

	/** The phone's otium-hmac flow with SoftwareKeys: card setup, a fresh card per tap at the next key's ATC, replenish after. */
	fun serveOtiumHmac(serverUrl: String, token: String, host: String, port: Int) {
		val keys = SoftwareKeys()
		val client = PayServerClient(serverUrl)
		val data = client.createCard(token, keys.public)
		println("card ${data.pan}")
		val replenish = { client.replenish(data.pan, keys::sign, Instant.now()).forEach(keys::import) }
		replenish()
		var current: HceCard? = null
		val card = {
			current ?: Instant.now().let { now -> HceCard(personalised(data, (keys.held(now).firstOrNull() ?: 1) - 1), keys.signer(now)) }.also { current = it }
		}
		serve(host, port, card) {
			current = null
			// Reason: an IOException here would read as "vpcd closed"; a failed replenish must stop the run loudly
			runCatching(replenish).getOrElse { throw IllegalStateException("replenish failed", it) }
		}
	}

	private fun personalised(data: CardData, atc: Int) = EmvCard(EmvCard.PROTOCOL_CONTACTLESS).also {
		CardPersonaliser.personalise(it, data, atc)
		it.reset()
	}

	private fun serve(host: String, port: Int, card: () -> HceCard, tapEnded: () -> Unit) {
		val vpcd = VSmartCardTCPProtocol().apply { connect(host, port) }
		println("card connected")
		try {
			while (true) when (vpcd.readCommand()) {
				VSmartCardTCPProtocol.APDU -> vpcd.writeData(card().process(vpcd.readData()))
				VSmartCardTCPProtocol.GET_ATR -> vpcd.writeData(ATR)
				// Reason: power off/reset ends a tap, same as the phone leaving the field
				VSmartCardTCPProtocol.POWER_OFF, VSmartCardTCPProtocol.RESET -> tapEnded()
			}
		} catch (closed: IOException) {
			println("vpcd closed: ${closed.message}")
		}
	}
}

fun main(args: Array<String>) {
	if (args[0] == "otium-hmac") {
		val token = System.getenv("PAY_OWNER_TOKEN") ?: error("PAY_OWNER_TOKEN not set")
		return VirtualCard.serveOtiumHmac(args[1], token, args.getOrElse(2) { "localhost" }, args.getOrElse(3) { "35963" }.toInt())
	}
	VirtualCard.serve(File(args[0]), args.getOrElse(1) { "localhost" }, args.getOrElse(2) { "35963" }.toInt())
}
