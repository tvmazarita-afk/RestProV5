
package com.restpro.caller.ui

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.telecom.Call
import com.restpro.caller.service.RestProInCallController

class CallActivity : Activity() {

    private lateinit var title: TextView
    private lateinit var number: TextView
    private lateinit var status: TextView

    private val listener: () -> Unit = {
        runOnUiThread { refreshScreen() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setBackgroundColor(0xFF101827.toInt())
        }

        title = TextView(this).apply {
            text = "RestPro Caller"
            textSize = 27f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }

        number = TextView(this).apply {
            textSize = 24f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 24, 8, 16)
        }

        status = TextView(this).apply {
            textSize = 17f
            setTextColor(0xFFB8C7DC.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 24)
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

        root.addView(title)
        root.addView(number)
        root.addView(status)
        root.addView(answer)
        root.addView(reject)
        root.addView(disconnect)

        setContentView(root)
        RestProInCallController.addListener(listener)
        refreshScreen()
    }

    private fun refreshScreen() {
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
}
