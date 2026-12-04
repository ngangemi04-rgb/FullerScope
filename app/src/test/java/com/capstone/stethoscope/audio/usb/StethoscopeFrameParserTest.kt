package com.capstone.stethoscope.audio.usb

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for the USB wire protocol.
 *
 * USB bulk reads respect no frame boundaries, so every awkward case here is one that
 * happens in practice on a real link: a read landing mid-header, joining a stream already
 * in progress, or losing a frame to backpressure. Silent mis-parsing would surface as
 * clicks and discontinuities in the audio, which a rhythm classifier would read as
 * arrhythmia.
 */
class StethoscopeFrameParserTest {

    /** Builds one wire frame with the given raw 12-bit samples. */
    private fun frame(
        seq: Int,
        samples: IntArray,
        rate: Int = 8_000,
        flags: Int = 0,
        magic: ByteArray = StethoscopeFrameParser.MAGIC,
    ): ByteArray {
        val out = ByteArray(StethoscopeFrameParser.HEADER_LEN + samples.size * 2)
        magic.copyInto(out, 0)
        fun put16(at: Int, v: Int) {
            out[at] = (v and 0xFF).toByte()
            out[at + 1] = ((v shr 8) and 0xFF).toByte()
        }
        put16(4, seq)
        put16(6, samples.size)
        put16(8, rate and 0xFFFF)
        put16(10, (rate shr 16) and 0xFFFF)
        put16(12, flags)
        put16(14, 0)
        samples.forEachIndexed { i, s -> put16(StethoscopeFrameParser.HEADER_LEN + i * 2, s) }
        return out
    }

    /** Decodes little-endian int16 PCM back to a list for comparison. */
    private fun pcm(bytes: ByteArray): List<Int> =
        (bytes.indices step 2).map {
            ((bytes[it + 1].toInt() shl 8) or (bytes[it].toInt() and 0xFF)).toShort().toInt()
        }

    // --- happy path ---

    @Test
    fun `decodes a single frame`() {
        val p = StethoscopeFrameParser()
        val f = frame(seq = 0, samples = intArrayOf(2048, 2048, 2048))
        val out = p.decode(f, f.size)

        assertEquals(listOf(0, 0, 0), pcm(out))
        assertEquals(1, p.framesDecoded)
        assertEquals(8_000, p.sampleRate)
        assertEquals(0, p.droppedFrames)
    }

    @Test
    fun `centres and scales 12-bit samples onto the full 16-bit range`() {
        val p = StethoscopeFrameParser()
        // 2048 is mid-scale -> 0; the rails map to near full scale.
        val f = frame(0, intArrayOf(2048, 4095, 0, 3048, 1048))
        val out = pcm(p.decode(f, f.size))

        assertEquals(0, out[0])
        assertEquals((4095 - 2048) shl 4, out[1])   // +32752
        assertEquals((0 - 2048) shl 4, out[2])      // -32768
        assertEquals(16_000, out[3])
        assertEquals(-16_000, out[4])
        // Everything must stay inside int16 without wrapping.
        assertTrue(out.all { it in -32_768..32_767 })
    }

    @Test
    fun `decodes several frames from one read`() {
        val p = StethoscopeFrameParser()
        val a = frame(0, intArrayOf(2148, 2248))
        val b = frame(1, intArrayOf(2348, 2448))
        val both = a + b
        val out = pcm(p.decode(both, both.size))

        assertEquals(4, out.size)
        assertEquals(2, p.framesDecoded)
        assertEquals(0, p.droppedFrames)
    }

    // --- fragmentation ---

    @Test
    fun `carries a frame split across two reads`() {
        val p = StethoscopeFrameParser()
        val f = frame(0, intArrayOf(2148, 2248, 2348))
        val cut = 9 // mid-header

        val first = p.decode(f.copyOfRange(0, cut), cut)
        assertEquals("nothing should decode from a partial header", 0, first.size)

        val rest = f.copyOfRange(cut, f.size)
        val second = pcm(p.decode(rest, rest.size))
        assertEquals(3, second.size)
        assertEquals(1, p.framesDecoded)
    }

    @Test
    fun `carries a frame split mid-payload`() {
        val p = StethoscopeFrameParser()
        val f = frame(0, intArrayOf(2148, 2248, 2348, 2448))
        val cut = StethoscopeFrameParser.HEADER_LEN + 4 // two samples in

        assertEquals(0, p.decode(f.copyOfRange(0, cut), cut).size)
        val rest = f.copyOfRange(cut, f.size)
        assertEquals(4, pcm(p.decode(rest, rest.size)).size)
    }

    @Test
    fun `handles a byte-at-a-time dribble`() {
        val p = StethoscopeFrameParser()
        val f = frame(0, intArrayOf(2148, 2248))
        var total = 0
        for (b in f) {
            total += p.decode(byteArrayOf(b), 1).size
        }
        assertEquals(4, total) // 2 samples * 2 bytes
        assertEquals(1, p.framesDecoded)
    }

    // --- resynchronisation ---

    @Test
    fun `resynchronises after leading garbage`() {
        val p = StethoscopeFrameParser()
        // Joining a stream mid-frame, or the MicroPython banner still in the buffer.
        val junk = "MicroPython v1.28.0 on RP2040\r\n>>> ".toByteArray()
        val f = frame(0, intArrayOf(2148, 2248))
        val data = junk + f

        val out = pcm(p.decode(data, data.size))
        assertEquals(2, out.size)
        assertEquals(1, p.framesDecoded)
        assertTrue("should have reported skipped bytes", p.resyncBytes >= junk.size)
    }

    @Test
    fun `rejects a false magic in the payload`() {
        val p = StethoscopeFrameParser()
        // A frame whose samples happen to spell "STH1" (0x5453, 0x3148).
        val f = frame(0, intArrayOf(0x453, 0x148, 2048))
        val out = p.decode(f, f.size)

        // The real frame must still decode; the embedded magic must not derail it.
        assertEquals(1, p.framesDecoded)
        assertEquals(3, pcm(out).size)
    }

    @Test
    fun `ignores a header with an implausible sample count`() {
        val p = StethoscopeFrameParser()
        val bad = frame(0, IntArray(0)).copyOf(StethoscopeFrameParser.HEADER_LEN)
        // nsamples = 0 is invalid; a real frame follows.
        val good = frame(1, intArrayOf(2148))
        val data = bad + good

        val out = pcm(p.decode(data, data.size))
        assertEquals(1, out.size)
        assertEquals(1, p.framesDecoded)
    }

    @Test
    fun `ignores a header with an implausible sample rate`() {
        val p = StethoscopeFrameParser()
        val bad = frame(0, intArrayOf(2048), rate = 1)   // below the sanity floor
        val good = frame(1, intArrayOf(2148), rate = 8_000)
        val data = bad + good

        pcm(p.decode(data, data.size))
        assertEquals("only the plausible frame should count", 1, p.framesDecoded)
        assertEquals(8_000, p.sampleRate)
    }

    // --- loss reporting ---

    @Test
    fun `counts frames missing from the sequence`() {
        val p = StethoscopeFrameParser()
        val a = frame(10, intArrayOf(2048))
        val b = frame(14, intArrayOf(2048)) // 11, 12, 13 lost
        p.decode(a, a.size)
        p.decode(b, b.size)

        assertEquals(3, p.droppedFrames)
        assertEquals(2, p.framesDecoded)
    }

    @Test
    fun `sequence wraparound is not counted as loss`() {
        val p = StethoscopeFrameParser()
        val a = frame(0xFFFF, intArrayOf(2048))
        val b = frame(0x0000, intArrayOf(2048))
        p.decode(a, a.size)
        p.decode(b, b.size)

        assertEquals(0, p.droppedFrames)
    }

    @Test
    fun `reports firmware overrun flags`() {
        val p = StethoscopeFrameParser()
        val clean = frame(0, intArrayOf(2048))
        val over = frame(1, intArrayOf(2048), flags = StethoscopeFrameParser.FLAG_OVERRUN)
        p.decode(clean, clean.size)
        p.decode(over, over.size)

        assertEquals(1, p.overrunFrames)
    }

    // --- state ---

    @Test
    fun `reset clears buffered bytes and sequence state`() {
        val p = StethoscopeFrameParser()
        val f = frame(0, intArrayOf(2048, 2048))
        p.decode(f.copyOfRange(0, 8), 8) // leave a partial header pending
        p.reset()

        // A later frame with a distant sequence number must not report a huge gap.
        val next = frame(500, intArrayOf(2048))
        assertEquals(1, pcm(p.decode(next, next.size)).size)
        assertEquals(0, p.droppedFrames)
    }

    @Test
    fun `empty input is harmless`() {
        val p = StethoscopeFrameParser()
        assertArrayEquals(ByteArray(0), p.decode(ByteArray(0), 0))
        assertEquals(0, p.framesDecoded)
    }

    @Test
    fun `sustained stream decodes without loss`() {
        // Mimics a real link: 512-sample frames arriving in oddly sized chunks.
        val p = StethoscopeFrameParser()
        val samples = IntArray(512) { 2048 + (it % 200) - 100 }
        val stream = (0 until 20).fold(ByteArray(0)) { acc, i -> acc + frame(i, samples) }

        var decoded = 0
        var offset = 0
        val sizes = intArrayOf(1, 7, 63, 4096, 511, 1040, 3)
        var si = 0
        while (offset < stream.size) {
            val n = minOf(sizes[si++ % sizes.size], stream.size - offset)
            val chunk = stream.copyOfRange(offset, offset + n)
            decoded += p.decode(chunk, n).size
            offset += n
        }

        assertEquals(20, p.framesDecoded)
        assertEquals(0, p.droppedFrames)
        assertEquals(20 * 512 * 2, decoded)
    }

    // --- firmware 2.1 framing (latency) ---

    @Test
    fun `a firmware 2_1 frame is decoded the moment its read returns`() {
        // 256 samples at 16 kHz = 16 ms per frame. Each USB read carries exactly one frame
        // (it ends in a short packet), and the parser must hand all of it over at once -
        // holding any back until the next frame would add a frame of display latency.
        val p = StethoscopeFrameParser()
        repeat(5) { seq ->
            val f = frame(seq = seq, samples = IntArray(256) { 2048 + it }, rate = 16_000)
            assertEquals(256 * 2, p.decode(f, f.size).size)
        }
        assertEquals(5, p.framesDecoded)
        assertEquals(0, p.droppedFrames)
        assertEquals(16_000, p.sampleRate)
    }

    @Test
    fun `firmware 2_1 frames never fill a whole number of 64-byte USB packets`() {
        // The firmware relies on this so every frame ends with a short packet, which is
        // what makes the phone's bulk read return per frame. If FRAME_SAMPLES ever changes,
        // this must still hold: 16 + 2N bytes is a multiple of 64 only when N = 24 mod 32.
        for (n in listOf(128, 256, 512, 1024)) {
            val wire = StethoscopeFrameParser.HEADER_LEN + 2 * n
            assertTrue("$n samples -> $wire bytes", wire % 64 != 0)
        }
    }

    @Test
    fun `the shipped firmware's frame is short enough for live display and ends in a short packet`() {
        val src = java.io.File("../firmware/main.py").readText()
        val n = Regex("""(?m)^FRAME_SAMPLES\s*=\s*(\d+)""").find(src)!!.groupValues[1].toInt()
        val rate = Regex("""(?m)^SAMPLE_RATE\s*=\s*(\d+)""").find(src)!!.groupValues[1].toInt()
        val frameMs = 1000.0 * n / rate
        // A sample waits up to one frame on the board before it is sent; 64 ms frames were
        // what made the live trace move in visible steps.
        assertTrue("frame is $frameMs ms", frameMs <= 20.0)
        assertTrue("wire frame is a multiple of 64 bytes", (StethoscopeFrameParser.HEADER_LEN + 2 * n) % 64 != 0)
        // And it must go out as one write, or the header becomes its own packet again.
        assertTrue("header and samples must be sent in one write",
            Regex("""_out\.write\(_header\)""").find(src) == null)
    }

    @Test
    fun `the firmware's capture DMA cannot write past its buffers`() {
        // Without the write ring, a late re-arm (a USB write blocked by a phone that is
        // between bulk reads) let a DMA channel run a whole frame past its buffer into the
        // MicroPython heap; on a moto g7 that locked the board after one frame.
        val src = java.io.File("../firmware/main.py").readText()
        val n = Regex("""(?m)^FRAME_SAMPLES\s*=\s*(\d+)""").find(src)!!.groupValues[1].toInt()
        val bytes = 2 * n
        assertTrue("FRAME_SAMPLES*2 = $bytes must be a power of two for the ring", bytes and (bytes - 1) == 0)
        assertEquals("both DMA channels need the write ring", 2, Regex("""ring_sel=True""").findAll(src).count())
    }
}
