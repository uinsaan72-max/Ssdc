package com.nutbot.auto

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }
        root.addView(TextView(this).apply {
            textSize = 16f
            text = "NutBot\n\n" +
                "1) Neeche button se Accessibility settings kholo, 'NutBot' ko ON karo.\n" +
                "2) Game kholo.\n" +
                "3) Screen ke right-upar wala '▶ START' dabao.\n" +
                "4) Rokne ke liye '■ STOP'.\n\n" +
                "Bot sirf: bolts ke tap, Level-complete par Next, aur ad ka Close/Skip dabata hai. " +
                "Ad ke 'Install' ya ad ke andar kabhi tap nahi karta."
        }, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(Button(this).apply {
            text = "Accessibility settings kholo"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        setContentView(root)
    }
}
