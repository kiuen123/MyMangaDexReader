package com.example.mymangadexreader.ui.viewmodel

/** Measures how long a chapter is read, counting only the time the reader is on screen. */
internal class ReadingTimer(private val now: () -> Long = System::currentTimeMillis) {
    private var running = false
    private var visible = false
    private var elapsedMillis = 0L
    private var countingSince = 0L

    fun start() {
        running = true
        elapsedMillis = 0L
        countingSince = now()
    }

    fun onVisible() {
        if (visible) return
        visible = true
        countingSince = now()
    }

    fun onHidden() {
        collect()
        visible = false
    }

    /** Seconds read since [start]. */
    fun stop(): Long {
        collect()
        running = false
        return (elapsedMillis / 1000L).also { elapsedMillis = 0L }
    }

    private fun collect() {
        val time = now()
        if (running && visible) elapsedMillis += time - countingSince
        countingSince = time
    }
}
