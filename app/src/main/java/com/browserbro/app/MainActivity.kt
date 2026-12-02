package com.browserbro.app

import android.app.Activity
import android.os.Bundle
import android.widget.TextView

/**
 * Blank launcher activity — exists only to prove the APK build pipeline works.
 * Later this becomes the browser + AI chat host.
 */
class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = TextView(this).apply {
            text = "Browser Bro — build pipeline OK"
            textSize = 18f
            setPadding(48, 48, 48, 48)
        }
        setContentView(view)
    }
}
