package com.sendspindroid.playback

import com.sendspindroid.sendspin.SendSpin
import com.sendspindroid.sendspin.SendSpinHost
import com.sendspindroid.sendspin.crypto.*
import com.sendspindroid.sendspin.decoder.AudioDecoderFactory
import com.sendspindroid.sendspin.pairing.PairingToken
import io.mockk.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The plugin's real host adapter, over a real WebSocket, against a real aiosendspin
 * 14.0.0 server (tests/interop/scenario14.py): token pairing as Music Assistant 2.11
 * performs it, audio delivery, a server-side drop, and a reconnect that must
 * authenticate with the stored long-term PSK without pairing again.
 *
 * Set SENDSPIN14_PYTHON (venv with aiosendspin[server]==14.0.0) and SENDSPIN14_SCENARIO.
 */
class SendSpinLiveInteropTest {
    @Test(timeout = 90_000) fun pairsStreamsAndReconnectsPairedAgainstAiosendspin14() {
        val python = System.getenv("SENDSPIN14_PYTHON")
        val scenario = System.getenv("SENDSPIN14_SCENARIO")
        assumeTrue("aiosendspin 14 interop not configured", python != null && scenario != null)
        val port = ServerSocket(0).use { it.localPort }
        val tokenFile = File.createTempFile("ss14", ".token").apply { delete() }
        val process = ProcessBuilder(python!!, "-I", scenario!!, port.toString(), tokenFile.path)
            .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val lines = LinkedBlockingQueue<String>()
        Thread { process.inputStream.bufferedReader().forEachLine { lines.put(it.trim()) } }.apply { isDaemon = true; start() }
        fun expect(word: String, seconds: Long) {
            val line = lines.poll(seconds, TimeUnit.SECONDS)
            assertNotNull("peer never said $word", line)
            assertTrue("expected $word, got $line", line!!.startsWith(word))
        }

        val identity = ClientIdentity.generate()
        val pairingPsk = ByteArray(32).also { java.security.SecureRandom().nextBytes(it) }
        val trust = InMemoryTrustStore(pairingPskId = PskId.derive(pairingPsk))
        val configStore = object : PairingConfigStore {
            override fun load() = PairingConfig(pairingPsk, unpairedAccessEnabled = false, dynamicPairingCodeEnabled = false)
            override fun setUnpairedAccess(enabled: Boolean) = !enabled
            override fun rotatePairingPsk(newPsk: ByteArray, claimedPskIds: Set<String>) = PairingConfigStore.RotateResult.Invalid
        }
        val host = mockk<SendSpinHost>(relaxed = true)
        every { host.clientIdentity() } returns identity
        every { host.trustStore() } returns trust
        every { host.pairingConfigStore() } returns configStore
        every { host.preferredCodec() } returns "pcm"
        every { host.softwareVersion } returns "Music Assistant Plugin interop"
        every { host.lowMemoryMode } returns true
        mockkObject(AudioDecoderFactory)
        every { AudioDecoderFactory.isCodecSupported(any()) } answers { firstArg<String>() == "pcm" }

        fun session(): Triple<SendSpin, CountDownLatch, CountDownLatch> {
            val audio = CountDownLatch(20) // ~2 s of 100 ms chunks
            val dropped = CountDownLatch(1)
            val callback = mockk<SendSpin.Callback>(relaxed = true)
            every { callback.onAudioChunk(any(), any()) } answers { audio.countDown(); Unit }
            every { callback.onDisconnected(any()) } answers { dropped.countDown(); Unit }
            return Triple(SendSpin("Interop Kiosk", callback, host), audio, dropped)
        }

        try {
            expect("READY", 20)
            val (first, audio1, dropped1) = session()
            first.connect("127.0.0.1:$port", "/sendspin")
            tokenFile.writeText(PairingToken.encode(identity.publicKey, pairingPsk))
            expect("PAIRED", 30)
            assertTrue("first session paired", first.isPaired)
            assertEquals(1, trust.listRecords().size)
            assertTrue("audio after pairing", audio1.await(15, TimeUnit.SECONDS))

            expect("DROPPED", 15)
            assertTrue("drop reported", dropped1.await(10, TimeUnit.SECONDS))
            first.destroy()

            // What ReceiverManager does on a retryable failure: a fresh receiver with the same stores.
            val (second, audio2, _) = session()
            second.connect("127.0.0.1:$port", "/sendspin")
            expect("REPAIRED_LONG_TERM", 30)
            assertTrue("second session authenticated with stored record", second.isPaired)
            assertEquals("no second pairing", 1, trust.listRecords().size)
            assertTrue("audio after reconnect", audio2.await(15, TimeUnit.SECONDS))
            expect("DONE", 20)
            assertEquals(0, process.waitFor(20, TimeUnit.SECONDS).let { process.exitValue() })
            second.destroy()
        } finally {
            process.destroyForcibly(); tokenFile.delete(); unmockkObject(AudioDecoderFactory)
        }
    }
}
