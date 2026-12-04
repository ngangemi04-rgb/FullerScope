package com.capstone.stethoscope.audio

import android.util.Log

/**
 * Timestamps for each stage of the live-waveform path, for measuring display latency:
 *
 *  - `usb`  — a USB bulk read returned and decoded (samples = what it carried)
 *  - `read` — the monitor/recorder loop got samples from the source
 *  - `emit` — a new frame was published to the live trace
 *  - `draw` — the trace's Canvas actually drew
 *
 * Read with `adb logcat -s LAT` and summarise with `tools/latency_report.py`.
 * Only on while Testing mode is switched on: one line per stage at ~60 Hz is noise
 * nobody needs in clinical use.
 */
object LatencyLog {
    @Volatile
    var enabled = false

    fun mark(stage: String, samples: Int = 0) {
        if (enabled) Log.d("LAT", "$stage n=$samples t=${System.nanoTime()}")
    }
}
