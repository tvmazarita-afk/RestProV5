
package com.restpro.caller.service

import android.telecom.Call
import android.telecom.InCallService
import android.telecom.VideoProfile
import java.util.Collections
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Controls active Telecom calls and connects the call UI to InCallService.
 */
object RestProInCallController {

    @Volatile
    private var service: InCallService? = null

    private val calls = CopyOnWriteArrayList<Call>()

    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    private val capturedIds =
        Collections.synchronizedSet(mutableSetOf<String>())

    /**
     * Prefer an incoming ringing call.
     * Otherwise prefer an active or dialing call.
     * Finally use the most recent non-disconnected call.
     */
    val activeCall: Call?
        get() {
            return calls.firstOrNull {
                it.state == Call.STATE_RINGING
            } ?: calls.lastOrNull {
                it.state == Call.STATE_ACTIVE ||
                it.state == Call.STATE_DIALING
            } ?: calls.lastOrNull {
                it.state == Call.STATE_HOLDING
            } ?: calls.lastOrNull {
                it.state != Call.STATE_DISCONNECTED
            }
        }

    fun attach(owner: InCallService, call: Call) {
        service = owner

        if (!calls.contains(call)) {
            calls.add(call)
        }

        notifyChanged()
    }

    fun detach(call: Call) {
        calls.remove(call)

        if (calls.isEmpty()) {
            service = null
        }

        notifyChanged()
    }

    fun addListener(listener: () -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged() {
        listeners.forEach { listener ->
            runCatching {
                listener.invoke()
            }
        }
    }

    fun markCaptured(id: String): Boolean {
        return capturedIds.add(id)
    }

    fun unmarkCaptured(id: String) {
        capturedIds.remove(id)
    }

    fun answer() {
        val call = activeCall ?: return

        if (call.state == Call.STATE_RINGING) {
            runCatching {
                call.answer(VideoProfile.STATE_AUDIO_ONLY)
            }
        }
    }

    fun reject() {
        val call = activeCall ?: return

        if (call.state == Call.STATE_RINGING) {
            runCatching {
                call.reject(false, null)
            }
        }
    }

    fun disconnect() {
        val call = activeCall ?: return

        if (call.state != Call.STATE_DISCONNECTED) {
            runCatching {
                call.disconnect()
            }
        }
    }

    fun hold() {
        val call = activeCall ?: return

        if (call.state == Call.STATE_ACTIVE) {
            runCatching {
                call.hold()
            }
        }
    }

    fun unhold() {
        val call = activeCall ?: return

        if (call.state == Call.STATE_HOLDING) {
            runCatching {
                call.unhold()
            }
        }
    }

    fun setMuted(muted: Boolean) {
        runCatching {
            service?.setMuted(muted)
        }
    }
}
