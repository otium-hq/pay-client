package hq.otium.pay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.net.ServerSocket
import kotlin.concurrent.thread

class VirtualCardTest {
	private fun hex(s: String): ByteArray = s.replace(" ", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()
	private fun ByteArray.hex(): String = joinToString("") { "%02X".format(it) }

	private val cardJson = """{"pan":"4761739001010010","psn":"01","expiry":"2912","profile":"visa-cvn18","mk_ac":"2F02C8B0E9CBC7B05B5167F7A1CDE6E5"}"""
	private val gpo = "80A8000023 8321 36004000 000000001000 000000000000 0840 0000000000 0840 261207 00 12345678 00"

	@Test
	fun servesTapsToVpcdAndKeepsAtc() {
		// Arrange: vpcd is the TCP server, the card connects to it; card already used up to ATC 01F4
		val dir = kotlin.io.path.createTempDirectory().toFile()
		val card = File(dir, "card.json").apply { writeText(cardJson) }
		File(dir, "card.json.atc").writeText("${0x01F4}")
		val vpcd = ServerSocket(0).apply { soTimeout = 5_000 }
		val launcher = thread { VirtualCard.serve(card, "localhost", vpcd.localPort) }
		val socket = vpcd.accept().apply { soTimeout = 5_000 }
		val input = DataInputStream(socket.getInputStream())
		val output = DataOutputStream(socket.getOutputStream())
		// vpcd frame: 2-byte big-endian length, then a 1-byte control code or an APDU
		fun send(frame: ByteArray) = output.run { writeShort(frame.size); write(frame); flush() }
		fun apdu(command: String): String { send(hex(command)); return ByteArray(input.readUnsignedShort()).also { input.readFully(it) }.hex() }
		fun tap(): String {
			send(byteArrayOf(POWER_ON))
			apdu("00A4040007A000000003101000")
			return apdu(gpo).also { send(byteArrayOf(POWER_OFF)) }
		}

		// Act
		tap()
		val second = tap()
		socket.close()
		launcher.join(5_000)

		// Assert
		assertTrue(second, second.contains("9F360201F6"))
		assertEquals("${0x01F6}", File(dir, "card.json.atc").readText())
	}

	private companion object {
		const val POWER_OFF: Byte = 0
		const val POWER_ON: Byte = 1
	}
}
