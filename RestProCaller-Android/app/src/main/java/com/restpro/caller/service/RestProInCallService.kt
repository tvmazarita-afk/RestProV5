
package com.restpro.caller.service

import android.content.Intent
import android.net.Uri
import android.telecom.Call
import android.telecom.InCallService
import android.util.Log
import com.restpro.caller.RestProCallerApp
import com.restpro.caller.data.local.DeliverySummaryEntity
import com.restpro.caller.data.local.DiagnosticEventEntity
import com.restpro.caller.data.local.PendingCallEntity
import com.restpro.caller.sync.CallSyncWorker
import com.restpro.caller.ui.CallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.nio.charset.StandardCharsets
import java.util.UUID

/**
 * Android Telecom owns the calls.
 * This service displays the call UI and records incoming caller IDs.
 */
class RestProInCallService : InCallService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val callbacks = mutableMapOf<Call, Call.Callback>()

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)

        Log.i(
            TAG,
            "CALL_ADDED state=${call.state} direction=${call.details.callDirection} handle=${call.details.handle}"
        )

        RestProInCallController.attach(this, call)

        val callback = object : Call.Callback() {

            override fun onDetailsChanged(
                call: Call,
                details: Call.Details
            ) {
                captureIncoming(call)
                RestProInCallController.notifyChanged()
            }

            override fun onStateChanged(
                call: Call,
                state: Int
            ) {
                Log.i(
                    TAG,
                    "CALL_STATE state=$state handle=${call.details.handle}"
                )

                RestProInCallController.notifyChanged()
            }
        }

        callbacks[call] = callback
        call.registerCallback(callback)

        captureIncoming(call)

        runCatching {
            startActivity(
                Intent(this, CallActivity::class.java).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                    )
                }
            )
        }.onFailure {
            Log.e(TAG, "Unable to launch call UI", it)
        }
    }

    override fun onCallRemoved(call: Call) {
        callbacks.remove(call)?.let {
            runCatching {
                call.unregisterCallback(it)
            }
        }

        RestProInCallController.detach(call)

        Log.i(TAG, "CALL_REMOVED")

        super.onCallRemoved(call)
    }

    private fun captureIncoming(call: Call) {
        val details = call.details

        if (details.callDirection != Call.Details.DIRECTION_INCOMING) {
            return
        }

        val handle = details.handle

        val number = handle
            ?.schemeSpecificPart
            ?.let(Uri::decode)
            ?.trim()
            .orEmpty()

        if (number.isBlank()) {
            Log.w(
                TAG,
                "INCOMING_NUMBER_UNAVAILABLE handle=$handle state=${call.state}"
            )

            recordDiagnostic(
                application as RestProCallerApp,
                "WARN",
                "تم رصد مكالمة واردة لكن رقم المتصل غير متاح من Android."
            )

            return
        }

        val app = application as RestProCallerApp

        val config = app.keystoreManager.loadDeviceConfig()

        if (!config.callsEnabled) {
            Log.i(TAG, "INCOMING_CAPTURE_SKIPPED callsEnabled=false")

            recordDiagnostic(
                app,
                "WARN",
                "تم رصد مكالمة واردة لكن استقبال المكالمات متوقف في إعداد الكمبيوتر."
            )

            return
        }

        val pairing = app.keystoreManager.loadPairing()

        if (pairing == null) {
            Log.w(TAG, "INCOMING_CAPTURE_SKIPPED not paired")

            recordDiagnostic(
                app,
                "ERROR",
                "تم رصد مكالمة واردة لكن الهاتف غير مقترن بالكمبيوتر."
            )

            return
        }

        val created = runCatching {
            details.creationTimeMillis
        }.getOrDefault(0L)

        val stableKey = "$number|$created|${details.callDirection}"
            .toByteArray(StandardCharsets.UTF_8)

        val callId = UUID.nameUUIDFromBytes(stableKey).toString()

        if (!RestProInCallController.markCaptured(callId)) {
            return
        }

        val now = if (created > 0L) {
            created
        } else {
            System.currentTimeMillis()
        }

        val deviceId = app.keystoreManager.getOrCreateDeviceId()

        scope.launch {
            try {
                val inserted = app.database.callDao().insertPendingWithSummary(
                    PendingCallEntity(
                        callId,
                        number,
                        now,
                        deviceId,
                        pairing.serverId
                    ),
                    DeliverySummaryEntity(
                        callId,
                        number,
                        now,
                        "PENDING",
                        0
                    )
                )

                Log.i(
                    TAG,
                    "INCOMING_CAPTURE_SAVED id=$callId inserted=$inserted number=$number"
                )

                if (inserted != -1L) {
                    recordDiagnostic(
                        app,
                        "INFO",
                        "تم التقاط رقم مكالمة واردة وحفظها محليًا في طابور الإرسال."
                    )

                    CallSyncWorker.enqueueImmediate(applicationContext)

                } else {
                    recordDiagnostic(
                        app,
                        "WARN",
                        "المكالمة موجودة بالفعل في الطابور ولم تتم إضافتها مرة أخرى."
                    )
                }

            } catch (t: Throwable) {
                RestProInCallController.unmarkCaptured(callId)

                Log.e(TAG, "INCOMING_CAPTURE_SAVE_FAILED id=$callId", t)

                recordDiagnostic(
                    app,
                    "ERROR",
                    "فشل حفظ المكالمة الواردة محليًا: ${t.javaClass.simpleName}."
                )
            }
        }
    }

    private fun recordDiagnostic(
        app: RestProCallerApp,
        level: String,
        message: String
    ) {
        scope.launch {
            runCatching {
                app.database.callDao().insertDiagnostic(
                    DiagnosticEventEntity(
                        timestampEpochMs = System.currentTimeMillis(),
                        category = "CALL",
                        level = level,
                        message = message.take(400)
                    )
                )

                app.database.callDao().trimDiagnostics()

            }.onFailure {
                Log.e(TAG, "Unable to persist call diagnostic", it)
            }
        }
    }

    companion object {
        private const val TAG = "RestProInCall"
    }
}
