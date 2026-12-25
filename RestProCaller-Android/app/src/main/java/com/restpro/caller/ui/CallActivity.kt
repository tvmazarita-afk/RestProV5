
package com.restpro.caller.ui

import android.app.Activity
import android.os.Bundle
import android.telecom.Call
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.net.Uri
import com.restpro.caller.service.RestProInCallController

class CallActivity : Activity() {

    private lateinit var title: TextView
    private lateinit var number: TextView
    private lateinit var status: TextView

    private lateinit var answerButton: Button
    private lateinit var rejectButton: Button
    private lateinit var disconnectButton: Button
    private lateinit var holdButton: Button

    private var isListenerRegistered = false

    private val listener: () -> Unit = {
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                refreshScreen()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        )

        createScreen()

        RestProInCallController.addListener(listener)
        isListenerRegistered = true

        refreshScreen()
    }

    private fun createScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setBackgroundColor(0xFF101827.toInt())
        }

        title = TextView(this).apply {
            text = "RestPro Caller"
            textSize = 28f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }

        number = TextView(this).apply {
            text = "في انتظار المكالمة"
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 28, 8, 18)
        }

        status = TextView(this).apply {
            textSize = 18f
            setTextColor(0xFFB8C7DC.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 28)
        }

        answerButton = Button(this).apply {
            text = "الرد على المكالمة"
            setOnClickListener {
                RestProInCallController.answer()
                refreshScreen()
            }
        }

        rejectButton = Button(this).apply {
            text = "رفض المكالمة"
            setOnClickListener {
                RestProInCallController.reject()
                refreshScreen()
            }
        }

        disconnectButton = Button(this).apply {
            text = "إنهاء المكالمة"
            setOnClickListener {
                RestProInCallController.disconnect()
                refreshScreen()
            }
        }

        holdButton = Button(this).apply {
            text = "انتظار المكالمة"
            setOnClickListener {
                val call = RestProInCallController.activeCall

                if (call?.state == Call.STATE_HOLDING) {
                    RestProInCallController.unhold()
                } else {
                    RestProInCallController.hold()
                }

                refreshScreen()
            }
        }

        root.addView(title)
        root.addView(number)
        root.addView(status)
        root.addView(answerButton)
        root.addView(rejectButton)
        root.addView(disconnectButton)
        root.addView(holdButton)

        setContentView(root)
    }

    private fun refreshScreen() {
        val call = RestProInCallController.activeCall

        if (call == null) {
            number.text = "لا توجد مكالمة نشطة"
            status.text = "في انتظار المكالمات"

            answerButton.visibility = View.GONE
            rejectButton.visibility = View.GONE
            disconnectButton.visibility = View.GONE
            holdButton.visibility = View.GONE

            return
        }

        val rawNumber = call.details.handle
            ?.schemeSpecificPart

        number.text = rawNumber
            ?.let { Uri.decode(it) }
            ?.takeIf { it.isNotBlank() }
            ?: "رقم المتصل غير متاح"

        when (call.state) {

            Call.STATE_RINGING -> {
                status.text = "مكالمة واردة"

                answerButton.visibility = View.VISIBLE
                rejectButton.visibility = View.VISIBLE
                disconnectButton.visibility = View.GONE
                holdButton.visibility = View.GONE
            }

            Call.STATE_DIALING -> {
                status.text = "جارٍ الاتصال"

                answerButton.visibility = View.GONE
                rejectButton.visibility = View.GONE
                disconnectButton.visibility = View.VISIBLE
                holdButton.visibility = View.GONE
            }

            Call.STATE_ACTIVE -> {
                status.text = "المكالمة متصلة"

                answerButton.visibility = View.GONE
                rejectButton.visibility = View.GONE
                disconnectButton.visibility = View.VISIBLE
                holdButton.visibility = View.VISIBLE
                holdButton.text = "انتظار المكالمة"
            }

            Call.STATE_HOLDING -> {
                status.text = "المكالمة قيد الانتظار"

                answerButton.visibility = View.GONE
                rejectButton.visibility = View.GONE
                disconnectButton.visibility = View.VISIBLE
                holdButton.visibility = View.VISIBLE
                holdButton.text = "استئناف المكالمة"
            }

            Call.STATE_DISCONNECTED -> {
                status.text = "انتهت المكالمة"

                answerButton.visibility = View.GONE
                rejectButton.visibility = View.GONE
                disconnectButton.visibility = View.GONE
                holdButton.visibility = View.GONE
            }

            else -> {
                status.text = "حالة المكالمة: ${call.state}"

                answerButton.visibility = View.GONE
                rejectButton.visibility = View.GONE
                disconnectButton.visibility = View.VISIBLE
                holdButton.visibility = View.GONE
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshScreen()
    }

    override fun onDestroy() {
        if (isListenerRegistered) {
            RestProInCallController.removeListener(listener)
            isListenerRegistered = false
        }

        super.onDestroy()
    }
}
