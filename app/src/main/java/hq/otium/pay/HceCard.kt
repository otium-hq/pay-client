package hq.otium.pay

import emvcardsimulator.api.EmvCard

/**
 * The card side of an HCE tap, free of Android types so it runs in JVM tests. PaymentService forwards to it.
 */
class HceCard(private val card: EmvCard) {
	fun process(apdu: ByteArray): ByteArray = card.transmit(apdu)

	fun deactivated() = card.reset()
}
