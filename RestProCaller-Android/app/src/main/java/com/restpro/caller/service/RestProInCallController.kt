package com.restpro.caller.service

import android.telecom.Call
import android.telecom.InCallService
import java.util.concurrent.CopyOnWriteArrayList

/** In-process bridge between Telecom's service and the call UI. */
object RestProInCallController {
    @Volatile private var service: InCallService? = null
    private val calls = CopyOnWriteArrayList<Call>()
    val activeCall: Call?
        get() = calls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: calls.lastOrNull { it.state != Call.STATE_DISCONNECTED }
    private val listeners = CopyOnWriteArrayList<() -> Unit>()
    private val capturedIds = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun attach(owner: InCallService, call: Call) {
        service = owner
        if (!calls.contains(call)) calls.add(call)
        notifyChanged()
    }

    fun detach(call: Call) {
        calls.remove(call)
        if (calls.isEmpty()) service = null
        notifyChanged()
    }

    fun addListener(listener: () -> Unit) { listeners.addIfAbsent(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    fun notifyChanged() { listeners.forEach { runCatching(it) } }
    fun markCaptured(id: String): Boolean = capturedIds.add(id)
    fun unmarkCaptured(id: String) { capturedIds.remove(id) }
    fun answer() { activeCall?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY) }
    fun reject() { activeCall?.reject(false, null) }
    fun disconnect() { activeCall?.disconnect() }
    fun hold() { activeCall?.hold() }
    fun unhold() { activeCall?.unhold() }
    fun setMuted(muted: Boolean) { service?.setMuted(muted) }
}
