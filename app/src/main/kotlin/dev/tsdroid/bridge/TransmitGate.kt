package dev.tsdroid.bridge

/** Only the control thread mutates this gate. Capture and JNI both validate the same ticket. */
internal class TransmitGate {
    enum class Route { CHANNEL, SWITCHING, WHISPER, FAILED }
    class Ticket(val mode: MicMode, val route: Route, val muted: Boolean)
    private var mode = MicMode.PTT
    private var channelMuted = true
    private var restoring = false
    private var forced = false
    private var zeroGain = false
    private var whisperMuted = false
    private var route = Route.CHANNEL
    private var revision = 0L

    @Volatile var ticket = Ticket(mode, route, true)
        private set

    private fun publish() {
        val blocked = when (route) {
            Route.CHANNEL -> channelMuted
            Route.WHISPER -> whisperMuted
            else -> true
        }
        ticket = Ticket(mode, route, forced || zeroGain || restoring || blocked)
    }

    fun configure(next: MicMode, silent: Boolean) {
        if (mode == next && zeroGain == silent) return
        if (mode != next) channelMuted = next == MicMode.PTT
        if (silent && next == MicMode.PTT) channelMuted = true
        mode = next
        zeroGain = silent
        publish()
    }

    fun mute(value: Boolean) {
        if (forced || restoring || (zeroGain && !value)) return
        if (route != Route.CHANNEL) {
            // A notification mute must silence a live whisper too, even if its
            // routing acknowledgement hasn't reached us yet.
            if (value) {
                channelMuted = true
                whisperMuted = true
                publish()
            }
            return
        }
        if (channelMuted == value) return
        channelMuted = value
        publish()
    }

    fun force(value: Boolean) {
        if (forced == value) return
        forced = value
        if (mode == MicMode.PTT) channelMuted = true
        publish()
    }

    fun switch(): Long {
        whisperMuted = false
        route = Route.SWITCHING
        if (mode == MicMode.PTT) channelMuted = true
        publish()
        return ++revision
    }

    fun complete(id: Long, whisper: Boolean, success: Boolean): Boolean {
        if (revision != id || route != Route.SWITCHING) return false
        route = when {
            !success -> Route.FAILED
            whisper -> Route.WHISPER
            else -> Route.CHANNEL
        }
        publish()
        return true
    }

    fun restoreChannel(waiting: Boolean, confirmed: Boolean = true) {
        restoring = waiting
        if (!confirmed) channelMuted = true
        publish()
    }

    fun newSession() {
        revision++
        route = Route.CHANNEL
        if (mode == MicMode.PTT) channelMuted = true
        publish()
    }

    fun accepts(frame: Ticket) = frame === ticket && !frame.muted
}
