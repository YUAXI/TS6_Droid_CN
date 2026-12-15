package dev.tsdroid.bridge

import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log

enum class VoiceRoute {
    AUTO, SPEAKER, EARPIECE, WIRED, BLUETOOTH;

    /** AUTO without a headset keeps the existing media output on phones and tablets. */
    fun resolve(available: Set<VoiceRoute>): VoiceRoute = when {
        this != AUTO && this in available -> this
        WIRED in available -> WIRED
        BLUETOOTH in available -> BLUETOOTH
        else -> AUTO
    }

    companion object {
        fun fromType(type: Int) = when (type) {
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> SPEAKER
            AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> EARPIECE
            AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_DEVICE,
            AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET -> WIRED
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
            AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID -> BLUETOOTH
            else -> AUTO
        }
    }
}

/** Service main thread only. No audio-mode changes while disconnected. */
@Suppress("DEPRECATION")
internal class VoiceRouter(private val manager: AudioManager, private val changed: (VoiceRoute, AudioDeviceInfo?) -> Unit) {
    private var running = false
    private var preference = VoiceRoute.AUTO
    private var selectedId: Int? = null
    private var managingMode = false
    private var sco = false
    private var oldSpeaker = false
    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { if (running) update() }
    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = schedule()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = schedule()
    }

    private fun schedule() {
        handler.removeCallbacks(refresh)
        if (running) handler.postDelayed(refresh, 150)
    }

    fun start() {
        if (running) return
        running = true
        runCatching { manager.registerAudioDeviceCallback(devices, handler) }
            .onFailure { Log.w("VoiceRouter", "Cannot monitor headset changes", it) }
        update()
    }

    fun prefer(route: VoiceRoute) {
        preference = route
        if (running) update()
    }

    private fun update() {
        try {
            val outputs = if (Build.VERSION.SDK_INT >= 31) manager.availableCommunicationDevices
                else manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).filter { it.type != AudioDeviceInfo.TYPE_BLUETOOTH_A2DP }
            val devicesByType = outputs.associateBy { VoiceRoute.fromType(it.type) }
            val choice = preference.resolve(devicesByType.keys)
            val device = devicesByType[choice]?.takeUnless { choice == VoiceRoute.AUTO }
            if (selectedId == device?.id) return
            clear()
            if (device == null) return
            if (Build.VERSION.SDK_INT < 31) oldSpeaker = manager.isSpeakerphoneOn
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            managingMode = true
            if (Build.VERSION.SDK_INT >= 31) {
                check(manager.setCommunicationDevice(device)) { "Communication device rejected" }
            } else {
                manager.isSpeakerphoneOn = choice == VoiceRoute.SPEAKER
                if (choice == VoiceRoute.BLUETOOTH) {
                    manager.startBluetoothSco()
                    sco = true
                    manager.isBluetoothScoOn = true
                }
            }
            selectedId = device.id
            changed(choice, device)
        } catch (e: Exception) {
            Log.w("VoiceRouter", "Device unavailable, returning to system output", e)
            clear()
        }
    }

    private fun clear() {
        if (!managingMode) return
        if (Build.VERSION.SDK_INT >= 31) {
            runCatching { manager.clearCommunicationDevice() }
        } else {
            if (sco) {
                runCatching { manager.stopBluetoothSco() }
                runCatching { manager.isBluetoothScoOn = false }
                sco = false
            }
            runCatching { manager.isSpeakerphoneOn = oldSpeaker }
        }
        runCatching { manager.mode = AudioManager.MODE_NORMAL }
        selectedId = null
        managingMode = false
        changed(VoiceRoute.AUTO, null)
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacks(refresh)
        runCatching { manager.unregisterAudioDeviceCallback(devices) }
        clear()
    }
}
