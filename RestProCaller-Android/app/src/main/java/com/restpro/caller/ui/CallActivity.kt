package com.restpro.caller.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.telecom.Call
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.ActivityCompat
import com.restpro.caller.service.RestProInCallController

/** Minimal functional UI required for a default dialer: incoming controls and ACTION_DIAL support. */
class CallActivity : Activity() {
    private lateinit var root: LinearLayout
    private var numberField: EditText? = null
    private var muted = false
    private val listener: () -> Unit = { runOnUiThread { render() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true); setTurnScreenOn(true)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        RestProInCallController.addListener(listener)
        render()
        handleDialIntent(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); handleDialIntent(intent); render() }
    override fun onDestroy() { RestProInCallController.removeListener(listener); super.onDestroy() }

    private fun handleDialIntent(intent: Intent?) {
        val data = intent?.data
        if (intent?.action == Intent.ACTION_DIAL && data != null) {
            val value = data.schemeSpecificPart.orEmpty()
            if (value.isNotBlank()) { renderDialer(value) }
        } else if (intent?.action == Intent.ACTION_DIAL) renderDialer("")
    }

    private fun render() {
        val call = RestProInCallController.activeCall
        if (call == null) {
            if (intent?.action == Intent.ACTION_DIAL) renderDialer(numberField?.text?.toString().orEmpty()) else finish()
            return
        }
        val details = call.details
        val number = details.handle?.schemeSpecificPart?.let { Uri.decode(it) }.orEmpty().ifBlank { "رقم غير متاح" }
        val incoming = details.callDirection == Call.Details.DIRECTION_INCOMING
        val stateText = when (call.state) {
            Call.STATE_RINGING -> "مكالمة واردة"
            Call.STATE_DIALING, Call.STATE_CONNECTING -> "جاري الاتصال"
            Call.STATE_ACTIVE -> "المكالمة متصلة"
            Call.STATE_HOLDING -> "المكالمة قيد الانتظار"
            Call.STATE_DISCONNECTED -> "انتهت المكالمة"
            else -> "حالة المكالمة: ${call.state}"
        }
        buildScreen("RestPro Caller", number, stateText) {
            if (call.state == Call.STATE_RINGING && incoming) {
                button("رد") { RestProInCallController.answer() }
                button("رفض") { RestProInCallController.reject(); finish() }
            } else {
                if (call.state == Call.STATE_ACTIVE) button("انتظار") { RestProInCallController.hold() }
                if (call.state == Call.STATE_HOLDING) button("استئناف") { RestProInCallController.unhold() }
                if (call.state == Call.STATE_ACTIVE) button(if (muted) "إلغاء كتم الصوت" else "كتم الصوت") {
                    muted = !muted
                    RestProInCallController.setMuted(muted)
                    render()
                }
                button("إنهاء المكالمة") { RestProInCallController.disconnect(); finish() }
            }
            button("إغلاق الشاشة") { finish() }
        }
    }

    private fun renderDialer(initial: String) {
        buildScreen("RestPro Caller", "إجراء مكالمة", "اكتب الرقم المطلوب الاتصال به") {
            val field = EditText(this).apply {
                hint = "رقم الهاتف"; setSingleLine(true); setText(initial)
                textSize = 22f; gravity = Gravity.CENTER
            }
            numberField = field
            root.addView(field)
            listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("*", "0", "#")).forEach { digits ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
                digits.forEach { digit ->
                    row.addView(Button(this).apply {
                        text = digit
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        setOnClickListener { field.append(digit) }
                    })
                }
                root.addView(row)
            }
            button("مسح آخر رقم") {
                val current = field.text?.toString().orEmpty()
                if (current.isNotEmpty()) field.setText(current.dropLast(1))
            }
            button("اتصال") {
                val number = field.text?.toString()?.trim().orEmpty()
                if (number.isNotBlank()) placeCall(number)
            }
            button("إغلاق") { finish() }
        }
    }

    private fun placeCall(number: String) {
        if (ActivityCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.CALL_PHONE), REQUEST_CALL)
            pendingNumber = number
            return
        }
        val telecom = getSystemService(TelecomManager::class.java)
        runCatching { telecom.placeCall(Uri.fromParts("tel", number, null), Bundle()) }
            .onFailure { showMessage("تعذر بدء المكالمة: ${it.message}") }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CALL && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            pendingNumber?.let(::placeCall); pendingNumber = null
        } else if (requestCode == REQUEST_CALL) showMessage("لازم تسمح بإجراء المكالمات لاستخدام الاتصال الصادر.")
    }

    private fun showMessage(message: String) = buildScreen("RestPro Caller", message, "") { button("إغلاق") { finish() } }

    private fun buildScreen(title: String, subtitle: String, status: String, content: LinearLayout.() -> Unit) {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48); setBackgroundColor(0xFF101827.toInt())
        }
        fun label(text: String, size: Float) { root.addView(TextView(this).apply { this.text=text; textSize=size; setTextColor(0xFFFFFFFF.toInt()); gravity=Gravity.CENTER; setPadding(8,16,8,16) }) }
        label(title, 24f); label(subtitle, 28f); if (status.isNotBlank()) label(status, 18f)
        content(root)
        setContentView(root)
    }
    private fun button(text: String, action: () -> Unit) {
        root.addView(Button(this).apply { this.text=text; setOnClickListener { action() } })
    }

    companion object {
        const val EXTRA_IN_CALL = "extra_in_call"
        private const val REQUEST_CALL = 4102
        @Volatile private var pendingNumber: String? = null
    }
}
