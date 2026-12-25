package com.restpro.caller.service

import android.net.Uri
import android.telecom.Call
import android.telecom.CallScreeningService
import com.restpro.caller.RestProCallerApp
import com.restpro.caller.data.local.DeliverySummaryEntity
import com.restpro.caller.data.local.DiagnosticEventEntity
import com.restpro.caller.data.local.PendingCallEntity
import com.restpro.caller.sync.CallSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.util.UUID

/**
 * خدمة التقاط أرقام المكالمات الواردة الرسمية من Android.
 *
 * الضمانات الإلزامية:
 * 1. التطبيق لا يصبح تطبيق الهاتف الافتراضي (لا ROLE_DIALER ولا InCallService).
 * 2. لا يرد على المكالمات ولا يرفضها ولا ينهيها ولا يكتمها.
 * 3. يحترم إعداد callsEnabled المرسل من RestPro Desktop.
 * 4. يمرّر المكالمة فورًا للتطبيق الأصلي، ثم يحفظ الرقم محليًا بمعرّف UUID دون مهلة إسقاط قصيرة.
 * 5. يسجل أي مشكلة في استخراج الرقم داخل جدول التشخيص لمعرفة السبب الفعلي.
 */
class RestProCallScreeningService : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val startedAt = System.currentTimeMillis()
        // هذا السطر يسبق قاعدة البيانات وكل عمليات المعالجة لإثبات دخول Android إلى callback.
        android.util.Log.i(
            "RestProCallScreening",
            "CALLBACK_ENTER at=$startedAt direction=${callDetails.callDirection} hasHandle=${callDetails.handle != null}"
        )
        // مرّر المكالمة فورًا للتطبيق الأصلي؛ لا ننتظر قاعدة البيانات أو الشبكة.
        runCatching { respondToCall(callDetails, CallResponse.Builder().build()) }
            .onFailure { android.util.Log.e("RestProCallScreening", "Failed to pass call through", it) }
        try {
            val app = applicationContext as RestProCallerApp
            // أول سجل داخل callback: يثبت أن Android استدعى الخدمة بالفعل.
            recordDiagnostic(app, "INFO", "وصل حدث إلى خدمة مراقبة المكالمات؛ الاتجاه=${callDetails.callDirection}؛ API=${android.os.Build.VERSION.SDK_INT}")

            if (callDetails.callDirection != Call.Details.DIRECTION_INCOMING) {
                recordDiagnostic(app, "INFO", "تم تجاهل الحدث لأنه ليس مكالمة واردة.")
                return
            }

            val pairing = app.keystoreManager.loadPairing()
            if (pairing == null) {
                recordDiagnostic(app, "ERROR", "تم رصد مكالمة واردة لكن لا يوجد اقتران محفوظ بالكمبيوتر.")
                return
            }

            val config = app.keystoreManager.loadDeviceConfig()
            if (!config.callsEnabled) {
                recordDiagnostic(app, "WARN", "تم رصد مكالمة واردة لكن إعداد استقبال المكالمات متوقف في إعدادات الجهاز المحفوظة.")
                return
            }

            val rawNumber = extractPhoneNumber(callDetails)
            if (rawNumber.isBlank()) {
                recordDiagnostic(app, "WARN", "تم رصد مكالمة واردة لكن Android لم يوفّر رقم المتصل (قد يكون مخفيًا أو غير متاح).")
                return
            }

            val callId = UUID.randomUUID().toString()
            val nowMs = System.currentTimeMillis()
            val deviceId = app.keystoreManager.getOrCreateDeviceId()
            // لا نستخدم مهلة 2.5 ثانية هنا: انتهاء المهلة كان قد يسقط المكالمة من الطابور
            // رغم أن رقمها تم التقاطه. استجابة Android أُرسلت بالفعل في بداية callback.
            val saved = runBlocking(Dispatchers.IO) {
                val inserted = app.database.callDao().insertPendingWithSummary(
                    PendingCallEntity(
                        callId = callId,
                        phoneNumber = rawNumber,
                        receivedAtEpochMs = nowMs,
                        deviceId = deviceId,
                        serverId = pairing.serverId
                    ),
                    DeliverySummaryEntity(
                        callId = callId,
                        maskedOrDisplayNumber = rawNumber,
                        receivedAtEpochMs = nowMs,
                        status = "PENDING",
                        attemptCount = 0
                    )
                )
                inserted != -1L
            }

            if (saved == true) {
                recordDiagnostic(app, "INFO", "نجح التقاط المكالمة وحفظ الرقم محليًا في طابور الإرسال.")
                CallSyncWorker.enqueueImmediate(applicationContext)
            } else {
                recordDiagnostic(app, "ERROR", "تم التقاط الرقم لكن تعذر إدخاله في طابور الإرسال المحلي.")
            }
        } catch (t: Throwable) {
            android.util.Log.e("RestProCallScreening", "Call screening callback failed", t)
            runCatching {
                val app = applicationContext as RestProCallerApp
                recordDiagnostic(app, "ERROR", "استثناء أثناء معالجة المكالمة: ${t.javaClass.simpleName}: ${t.message ?: "بدون تفاصيل"}")
            }
        } finally {
            android.util.Log.i("RestProCallScreening", "Callback finished in ${System.currentTimeMillis() - startedAt}ms")
        }
    }

    private fun recordDiagnostic(app: RestProCallerApp, level: String, message: String) {
        val tag = "RestProCallScreening"
        // Logcat أولًا؛ لا تجعل ظهور التشخيص معتمدًا على نجاح Room أو سرعة القرص.
        when (level) {
            "ERROR" -> android.util.Log.e(tag, message)
            "WARN" -> android.util.Log.w(tag, message)
            else -> android.util.Log.i(tag, message)
        }
        runCatching {
            runBlocking(Dispatchers.IO) {
                app.database.callDao().insertDiagnostic(
                    DiagnosticEventEntity(
                        timestampEpochMs = System.currentTimeMillis(),
                        category = "CALL",
                        level = level,
                        message = message.take(400)
                    )
                )
                app.database.callDao().trimDiagnostics()
            }
        }.onFailure {
            android.util.Log.e(tag, "Failed to persist call diagnostic: ${it.message}", it)
        }
    }

    private fun extractPhoneNumber(callDetails: Call.Details): String {
        val handlePart = callDetails.handle?.schemeSpecificPart?.let { Uri.decode(it) }?.trim().orEmpty()
        if (handlePart.isNotBlank()) return handlePart

        val gatewayPart = callDetails.gatewayInfo?.originalAddress?.schemeSpecificPart
            ?.let { Uri.decode(it) }?.trim().orEmpty()
        if (gatewayPart.isNotBlank()) return gatewayPart

        return ""
    }
}
