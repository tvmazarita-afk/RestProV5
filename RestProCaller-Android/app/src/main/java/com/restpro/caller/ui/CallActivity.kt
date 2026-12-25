
package com.restpro.caller.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.Call
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.restpro.caller.service.RestProInCallController

class CallActivity : Activity() {

    private lateinit var number: TextView
    private lateinit var status: TextView
    private lateinit var dialInput: EditText
    private lateinit var dialPanel: LinearLayout
    private lateinit var callControls: LinearLayout

    private val listener: () -> Unit = {
        runOnUiThread { refreshScreen() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        buildScreen()
        RestProInCallController.addListener(listener)

        if (intent?.action == Intent.ACTION_DIAL) {
            showDialer(intent?.data?.schemeSpecificPart)
        } else {
            showCallScreen()
        }
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 32, 24, 32)
            setBackgroundColor(0xFF101827.toInt())
        }

        val title = TextView(this).apply {
            text = "RestPro Caller"
            textSize = 27f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }

        number = TextView(this).apply {
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 24, 8, 16)
        }

        status = TextView(this).apply {
            textSize = 17f
            setTextColor(0xFFB8C7DC.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 20)
        }

        dialInput = EditText(this).apply {
            textSize = 24f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF9AA8BC.toInt())
            hint = "اكتب رقم الهاتف"
            gravity = Gravity.CENTER
            singleLine = true
            setPadding(12, 12, 12, 12)
        }

        dialPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val digits = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("*", "0", "#")
        )

        digits.forEach { line ->
            val row = LinearLayout(this).apply {
                gravity = Gravity.CENTER
            }

            line.forEach { digit ->
                val button = Button(this).apply {
                    text = digit
                    textSize = 21f
                    setOnClickListener {
                        dialInput.append(digit)
                    }
                }
                row.addView(button, LinearLayout.LayoutParams(0, 58, 1f))
            }

            dialPanel.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    62
                )
            )
        }

        val delete = Button(this).apply {
            text = "مسح"
            setOnClickListener {
                val current = dialInput.text
                if (current.isNotEmpty()) {
                    current.delete(current.length - 1, current.length)
                }
            }
        }

        val dial = Button(this).apply {
            text = "اتصال"
            setOnClickListener {
                placeOutgoingCall()
            }
        }

        dialPanel.addView(delete)
        dialPanel.addView(dial)

        callControls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        val answer = Button(this).apply {
            text = "رد على المكالمة"
            setOnClickListener {
                RestProInCallController.answer()
                refreshScreen()
            }
        }

        val reject = Button(this).apply {
            text = "رفض المكالمة"
            setOnClickListener {
                RestProInCallController.reject()
                finish()
            }
        }

        val disconnect = Button(this).apply {
            text = "إنهاء المكالمة"
            setOnClickListener {
                RestProInCallController.disconnect()
                finish()
            }
        }

        callControls.addView(answer)
        callControls.addView(reject)
        callControls.addView(disconnect)

        root.addView(title)
        root.addView(number)
        root.addView(status)
        root.addView(dialInput)
        root.addView(dialPanel)
        root.addView(callControls)

        setContentView(root)
    }

    private fun showDialer(initialNumber: String?) {
        dialInput.setText(initialNumber.orEmpty())
        dialInput.setSelection(dialInput.text.length)

        number.text = "إجراء اتصال"
        status.text = "أدخل الرقم الذي تريد الاتصال به"

        dialInput.visibility = android.view.View.VISIBLE
        dialPanel.visibility = android.view.View.VISIBLE
        callControls.visibility = android.view.View.GONE
    }

    private fun showCallScreen() {
        dialInput.visibility = android.view.View.GONE
        dialPanel.visibility = android.view.View.GONE
        callControls.visibility = android.view.View.VISIBLE
        refreshScreen()
    }

    private fun placeOutgoingCall() {
        val phoneNumber = dialInput.text.toString().trim()

        if (phoneNumber.isBlank()) {
            Toast.makeText(this, "اكتب رقم الهاتف أولاً", Toast.LENGTH_SHORT).show()
            return
        }

        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(
                arrayOf(Manifest.permission.CALL_PHONE),
                REQUEST_CALL_PERMISSION
            )
            return
        }

        runCatching {
            val telecomManager =
                getSystemService(TELECOM_SERVICE) as TelecomManager

            telecomManager.placeCall(
                Uri.fromParts("tel", phoneNumber, null),
                Bundle()
            )
        }.onFailure {
            Toast.makeText(
                this,
                "تعذر بدء الاتصال: ${it.message}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    @Deprecated("Deprecated by Android")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == REQUEST_CALL_PERMISSION &&
            grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            placeOutgoingCall()
        } else if (requestCode == REQUEST_CALL_PERMISSION) {
            Toast.makeText(
                this,
                "لازم تسمح بإذن الاتصال لإجراء المكالمات الصادرة",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun refreshScreen() {
        if (!::number.isInitialized) return

        val call = RestProInCallController.activeCall

        if (call == null) {
            number.text = "لا توجد مكالمة نشطة"
            status.text = ""
            return
        }

        number.text = call.details.handle?.schemeSpecificPart
            ?: "رقم غير متاح"

        status.text = when (call.state) {
            Call.STATE_RINGING -> "مكالمة واردة"
            Call.STATE_DIALING -> "جارٍ الاتصال"
            Call.STATE_ACTIVE -> "المكالمة متصلة"
            Call.STATE_HOLDING -> "المكالمة قيد الانتظار"
            Call.STATE_DISCONNECTED -> "انتهت المكالمة"
            else -> "حالة المكالمة: ${call.state}"
        }
    }

    override fun onDestroy() {
        RestProInCallController.removeListener(listener)
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_CALL_PERMISSION = 7001
    }
}
