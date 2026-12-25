
package com.restpro.caller.ui

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

/**
 * شاشة معلومات فقط.
 * لا تتحكم في المكالمات ولا تتطلب دور تطبيق الهاتف الافتراضي.
 */
class CallActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (android.os.Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        showScreen()
    }

    private fun showScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 48, 32, 48)
            setBackgroundColor(0xFF101827.toInt())
        }

        val title = TextView(this).apply {
            text = "RestPro Caller"
            textSize = 26f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 16)
        }

        val message = TextView(this).apply {
            text = "خدمة استقبال المكالمات تعمل من خلال Android."
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 16)
        }

        val close = android.widget.Button(this).apply {
            text = "إغلاق"
            setOnClickListener { finish() }
        }

        root.addView(title)
        root.addView(message)
        root.addView(close)

        setContentView(root)
    }
}
