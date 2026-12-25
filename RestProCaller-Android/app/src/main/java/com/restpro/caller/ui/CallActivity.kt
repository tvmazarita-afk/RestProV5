
package com.restpro.caller.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.Call
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.restpro.caller.service.RestProInCallController

class CallActivity : Activity() {

    private lateinit var title: TextView
    private lateinit var number: TextView
    private lateinit var status: TextView
    private lateinit var dialInput: EditText

    private lateinit var dialPad: LinearLayout
    private lateinit var callButton: Button
    private lateinit var answerButton: Button
    private lateinit var rejectButton: Button
    private lateinit var disconnectButton: Button
    private lateinit var holdButton: Button

    private var isListenerRegistered = false
    private var pendingNumber: String? = null

    private val listener: () -> Unit = {
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                refreshScreen()
            }
        }
    }

    companion object {
        private const val REQUEST_CALL_PHONE = 101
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
        handleDialIntent(intent)

        RestProInCallController.addListener(listener)
        isListenerRegistered = true

        refreshScreen()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDialIntent(intent)
        refreshScreen()
    }

    private fun handleDialIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_DIAL &&
            intent?.action != Intent.ACTION_VIEW
        ) {
            return
        }

        val incomingNumber = intent.data
            ?.takeIf { it.scheme == "tel" }
            ?.schemeSpecificPart
            ?.let(Uri::decode)
            .orEmpty()

        if (incomingNumber.isNotBlank()) {
            dialInput.setText(incomingNumber)
            dialInput.setSelection(dialInput.text.length)
        }
    }

    private fun createScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 24, 24, 24)
            setBackgroundColor(0xFF101827.toInt())
        }

        title = TextView(this).apply {
            text = "RestPro Caller"
            textSize = 28f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }

        number = TextView(this).apply {
            text = "أدخل رقم الهاتف"
            textSize = 23f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 18, 8, 12)
        }

        status = TextView(this).apply {
            textSize = 17f
            setTextColor(0xFFB8C7DC.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 18)
        }

        dialInput = EditText(this).apply {
            hint = "اكتب رقم الهاتف"
            textSize = 25f
            setTextColor(0xFFFFFFFF.toInt())
            setHintTextColor(0xFF8996A8.toInt())
            gravity = Gravity.CENTER
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            setSingleLine(true)
        }

        dialPad = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        addKeyRow("1", "2", "3")
        addKeyRow("4", "5", "6")
        addKeyRow("7", "8", "9")
        addKeyRow("*", "0", "#")

        val editingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        val clearButton = Button(this).apply {
            text = "مسح"
            setOnClickListener {
                dialInput.text.clear()
            }
        }

        val deleteButton = Button(this).apply {
            text = "⌫"
            setOnClickListener {
                val current = dialInput.text
                if (current.isNotEmpty()) {
                    current.delete(current.length - 1, current.length)
                }
            }
        }

        editingRow.addView(
            clearButton,
            weightedParams()
        )
        editingRow.addView(
            deleteButton,
            weightedParams()
        )

        callButton = Button(this).apply {
            text = "اتصال"
            textSize = 19f
            setOnClickListener {
                startOutgoingCall()
            }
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

        dialPad.addView(dialInput)
        dialPad.addView(editingRow)
        dialPad.addView(callButton)

        val scrollContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        scrollContent.addView(title)
        scrollContent.addView(number)
        scrollContent.addView(status)
        scrollContent.addView(dialPad)
        scrollContent.addView(answerButton)
        scrollContent.addView(rejectButton)
        scrollContent.addView(disconnectButton)
        scrollContent.addView(holdButton)

        val scrollView = ScrollView(this).apply {
            isFillViewport = true
            addView(scrollContent)
        }

        root.addView(
            scrollView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        )

        setContentView(root)
    }

    private fun addKeyRow(
        first: String,
        second: String,
        third: String
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        listOf(first, second, third).forEach { key ->
            val button = Button(this).apply {
                text = key
                textSize = 23f
                setOnClickListener {
                    dialInput.append(key)
                }
            }

            row.addView(button, weightedParams())
        }

        dialPad.addView(row)
    }

    private fun weightedParams(): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ).apply {
            setMargins(4, 4, 4, 4)
        }
    }

    private fun startOutgoingCall() {
        val phoneNumber = dialInput.text
            .toString()
            .trim()

        if (phoneNumber.isBlank()) {
            Toast.makeText(
                this,
                "اكتب رقم الهاتف أولاً",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val cleanNumber = phoneNumber.filter {
            it.isDigit() || it == '+' || it == '*' || it == '#'
        }

        if (cleanNumber.isBlank()) {
            Toast.makeText(
                this,
                "رقم الهاتف غير صحيح",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (checkSelfPermission(Manifest.permission.CALL_PHONE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            pendingNumber = cleanNumber

            requestPermissions(
                arrayOf(Manifest.permission.CALL_PHONE),
                REQUEST_CALL_PHONE
            )

            return
        }

        placeOutgoingCall(cleanNumber)
    }

    private fun placeOutgoingCall(phoneNumber: String) {
        try {
            val telecomManager =
                getSystemService(TELECOM_SERVICE) as TelecomManager

            val uri = Uri.fromParts(
                "tel",
                phoneNumber,
                null
            )

            telecomManager.placeCall(
                uri,
                Bundle()
            )

            status.text = "جارٍ بدء الاتصال..."

        } catch (e: SecurityException) {
            Toast.makeText(
                this,
                "لا توجد صلاحية لإجراء الاتصال",
                Toast.LENGTH_LONG
            ).show()

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "تعذر بدء الاتصال: ${e.javaClass.simpleName}",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    @Deprecated("Deprecated by Android API")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (requestCode == REQUEST_CALL_PHONE) {
            val phoneNumber = pendingNumber
            pendingNumber = null

            if (grantResults.isNotEmpty() &&
                grantResults[0] == PackageManager.PERMISSION_GRANTED &&
                phoneNumber != null
            ) {
                placeOutgoingCall(phoneNumber)
            } else {
                Toast.makeText(
                    this,
                    "لا يمكن إجراء الاتصال بدون الصلاحية",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun refreshScreen() {
        val call = RestProInCallController.activeCall

        if (call == null) {
            number.text = "أدخل رقم الهاتف"
            status.text = "جاهز لإجراء اتصال"

            dialPad.visibility = View.VISIBLE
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

        dialPad.visibility = View.GONE

        when (call.state) {

            Call.STATE_RINGING -> {
                status.text = "مكالمة واردة"

                answerButton.visibility = View.VISIBLE
                rejectButton.visibility = View.VISIBLE
                disconnectButton.visibility = View.GONE
                holdButton.visibility = View.GONE
            }

            Call.STATE_DIALING,
            Call.STATE_CONNECTING -> {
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
