package dev.tsdroid.service

import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tsdroid.bridge.AudioBridge
import dev.tsdroid.bridge.TsClient
import dev.tsdroid.bridge.WhisperVoiceTargets
import dev.tsdroid.data.PrivateConversations
import dev.tslib.User

// On reconnect, resolve a held list against the new client IDs before re-opening the gate.
object WhisperManager {

    private const val TAG = "WhisperManager"

    private var tsClient: TsClient? = null

    /** The capture path, so a hold can open and close the microphone itself. */
    private var audioBridge: AudioBridge? = null

    /** Current target list. Compose observes this directly. */
    var targets: WhisperTargets by mutableStateOf(WhisperTargets())
        private set

    enum class Owner { SCREEN, OVERLAY }
    private var owner by mutableStateOf<Owner?>(null)
    val isHolding: Boolean get() = owner != null
    val hasTargets: Boolean get() = !targets.isEmpty
    var isRouted by mutableStateOf(false)
        private set
    val canHold: Boolean get() = targets.isNotEmpty && !isHolding

    fun attach(client: TsClient, audio: AudioBridge) {
        if (tsClient !== client) owner = null
        tsClient = client
        audioBridge = audio
        isRouted = false
        if (isHolding) {
            audio.routeVoice(voiceTargets(), whisper = true) { isRouted = it }
        } else {
            audio.newSession()
        }
    }

    fun detach() {
        tsClient = null
        audioBridge = null
        targets = WhisperTargets()
        owner = null
        isRouted = false
    }

    fun beginHoldWithMic(source: Owner): Boolean {
        val audio = audioBridge ?: return false
        if (!canHold || tsClient?.isConnected != true) return false
        owner = source
        audio.routeVoice(voiceTargets(), whisper = true) { isRouted = it }
        return true
    }

    fun endHoldWithMic(source: Owner) {
        if (owner != source) return
        owner = null
        isRouted = false
        audioBridge?.routeVoice(EMPTY_TARGETS, whisper = false) {}
    }

    // ── 目标列表 ────────────────────────────────────────────

    /**
     * Add or remove a member target.
     *
     * @return false when the list is full and the member could not be added
     */
    fun toggleClient(user: User): Boolean = toggle(PrivateConversations.keyFor(user.uid, user.id))

    /**
     * Add or remove a whole channel from the whisper list.
     *
     * @return false when the list is full and the channel could not be added
     */
    fun toggleChannel(channelId: Long): Boolean {
        if (isHolding) return false
        val updated = targets.toggleChannel(channelId)
        if (updated == targets) {
            Log.w(TAG, "Whisper list is full (${WhisperRouting.MAX_TARGETS}); channel $channelId not added")
            return false
        }
        targets = updated
        Log.i(TAG, "Whisper targets: ${describe()}")
        return true
    }

    /**
     * Add or remove a server group from the whisper list.
     *
     * The native layer resolves the group's membership on every packet, so this
     * is one entry no matter how many members it has, and members who join the
     * group later are included automatically.
     *
     * @return false when the list is full and the group could not be added
     */
    fun toggleGroup(groupId: Long): Boolean {
        if (isHolding) return false
        val updated = targets.toggleGroup(groupId)
        if (updated == targets) {
            Log.w(TAG, "Whisper list is full (${WhisperRouting.MAX_TARGETS}); group $groupId not added")
            return false
        }
        targets = updated
        Log.i(TAG, "Whisper targets: ${describe()}")
        return true
    }

    /** Publish one confirmed edit. Never change recipients under a held microphone. */
    fun replaceTargets(next: WhisperTargets): Boolean {
        if (isHolding || next.size > WhisperRouting.MAX_TARGETS) return false
        targets = next
        return true
    }

    /** Clear the whisper list (and end any hold that is live). */
    fun stop() {
        if (targets.isEmpty && !isHolding) return
        owner?.let(::endHoldWithMic)
        targets = WhisperTargets()
        Log.i(TAG, "Whisper list cleared")
    }

    // ── 内部 ────────────────────────────────────────────────

    private fun toggle(key: String): Boolean {
        if (isHolding) return false
        val updated = targets.toggleClient(key)
        // Equal means the toggle was refused: only a full list refuses, and only
        // when adding — removing always shrinks the list.
        if (updated == targets) {
            Log.w(TAG, "Whisper list is full (${WhisperRouting.MAX_TARGETS}); $key not added")
            return false
        }
        targets = updated
        Log.i(TAG, "Whisper targets: ${describe()}")
        return true
    }

    private fun describe() =
        "${targets.clients.size} client(s), ${targets.channels.size} channel(s), ${targets.groups.size} group(s)"

    private fun voiceTargets() = WhisperRouting.resolve(targets, onlineClientIds())

    private fun onlineClientIds(): Map<String, Int> {
        val client = tsClient ?: return emptyMap()
        val map = HashMap<String, Int>()
        for (user in client.users.value) {
            map[PrivateConversations.keyFor(user.uid, user.id)] = user.id
        }
        return map
    }

    /** "No whisper routing": the native set is cleared and voice returns to the channel. */
    private val EMPTY_TARGETS = WhisperVoiceTargets(IntArray(0), LongArray(0), LongArray(0))
}
