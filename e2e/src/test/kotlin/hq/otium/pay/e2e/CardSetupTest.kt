package hq.otium.pay.e2e

import org.junit.Assert.assertTrue
import org.junit.Test
import org.testcontainers.containers.GenericContainer
import org.testcontainers.containers.wait.strategy.Wait
import org.testcontainers.utility.DockerImageName

/** Card setup on the attached device (ANDROID_SERIAL) against a throwaway pay-server container. */
class CardSetupTest {
	@Test
	fun issuesACardAndUploadsItsKeys() {
		// arrange
		// Reason: emulators have no Google-rooted attestation, so they get pay-server's no-attestation profile
		val emulator = adb("shell", "getprop", "ro.boot.qemu").trim() == "1"
		val server = GenericContainer<Nothing>(DockerImageName.parse(System.getProperty("payServerImage"))).apply {
			addEnv("ENV", if (emulator) "loop" else "beta")
			addEnv("PAY_IMK", TEST_IMK)
			addEnv("PAY_OWNER_TOKEN", OWNER_TOKEN)
			addEnv("PAY_REGISTER_TOKEN", REGISTER_TOKEN)
			addExposedPort(PORT)
			// Reason: the image has no /data; an in-memory mount gives pay-server a database that dies with the container
			tmpFsMapping = mapOf("/data" to "rw")
			setWaitStrategy(Wait.forLogMessage(".*Application startup complete.*", 1))
		}
		server.use {
			it.start()
			val port = it.getMappedPort(PORT)
			// Reason: the phone reaches the container over USB, so http stays off any network
			adb("reverse", "tcp:$port", "tcp:$port")
			// act
			val output = adb(
				"shell", "am", "instrument", "-w", "-e", "class", "hq.otium.pay.CardSetupTest",
				"-e", "payServerUrl", "http://localhost:$port", "-e", "payServerToken", OWNER_TOKEN,
				"hq.otium.pay.test/androidx.test.runner.AndroidJUnitRunner",
			)
			adb("reverse", "--remove", "tcp:$port")
			// assert
			assertTrue(output, "OK (1 test)" in output)
			assertTrue(it.logs, Regex("POST /cards/\\d+/keys HTTP/1.1\" 200").containsMatchIn(it.logs))
		}
	}

	private fun adb(vararg args: String): String {
		val process = ProcessBuilder("adb", *args).redirectErrorStream(true).start()
		val output = process.inputStream.bufferedReader().readText()
		check(process.waitFor() == 0) { "adb ${args.joinToString(" ")} failed: $output" }
		return output
	}

	companion object {
		private const val PORT = 8000
		// Test-only secrets: the container is thrown away after the test
		private const val TEST_IMK = "00112233445566778899AABBCCDDEEFF"
		private const val OWNER_TOKEN = "e2e-owner"
		private const val REGISTER_TOKEN = "e2e-register"
	}
}
