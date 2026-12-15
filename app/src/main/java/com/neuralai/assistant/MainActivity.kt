package com.neuralai.assistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import java.util.concurrent.Executors
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var chat: TextView
    private lateinit var status: TextView
    private var receiverRegistered = false
    private val answerExecutor = Executors.newSingleThreadExecutor()

    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val line = intent?.getStringExtra(VoiceService.EXTRA_MESSAGE) ?: return
            chat.append("\n\n$line")
            status.text = if (line == "Listening…") "● Listening continuously" else "Ready / processing"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(12, 15, 28)
        window.navigationBarColor = android.graphics.Color.rgb(12, 15, 28)
        buildScreen()
        if (getSharedPreferences("neural", MODE_PRIVATE).getString("api_key", "").isNullOrBlank()) showApiKeyDialog()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(22, 28, 22, 18)
            setBackgroundColor(android.graphics.Color.rgb(12, 15, 28))
        }
        val title = TextView(this).apply {
            text = "NEURAL AI"
            textSize = 28f
            setTextColor(android.graphics.Color.WHITE)
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Ready • Voice in, text out"
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(android.graphics.Color.rgb(90, 210, 170))
            setPadding(0, 12, 0, 18)
        }
        chat = TextView(this).apply {
            text = "Welcome to NEURAL AI. Add your Gemini API key, then tap Start Listening.\n\nAnswers appear here as text. The app never speaks replies aloud."
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(14, 14, 14, 14)
        }
        val scroll = ScrollView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(25, 30, 48))
            addView(chat)
        }
        val questionInput = EditText(this).apply {
            hint = "Type your question…"
            setSingleLine(false)
            setTextColor(android.graphics.Color.WHITE)
            setHintTextColor(android.graphics.Color.LTGRAY)
        }
        val send = Button(this).apply {
            text = "SEND QUESTION"
            setOnClickListener {
                val question = questionInput.text.toString().trim()
                if (question.isNotEmpty()) {
                    questionInput.text.clear()
                    chat.append("\\n\\nYou: $question\\nNEURAL AI: Thinking…")
                    status.text = "Getting your answer…"
                    answerExecutor.execute {
                        val answer = try { GeminiClient.ask(this@MainActivity, question) }
                        catch (e: Exception) { "Sorry, I couldn't answer: ${e.message ?: "Check your internet and API key."}" }
                        runOnUiThread {
                            chat.append("\\n$answer")
                            status.text = "Ready"
                        }
                    }
                }
            }
        }
        val start = Button(this).apply {
            text = "START LISTENING"
            setOnClickListener { startListening() }
        }
        val stop = Button(this).apply {
            text = "STOP LISTENING"
            setOnClickListener { stopListening() }
        }
        val key = Button(this).apply {
            text = "SET GEMINI API KEY"
            setOnClickListener { showApiKeyDialog() }
        }
        val language = Button(this).apply {
            text = "LANGUAGE: " + if (getSharedPreferences("neural", MODE_PRIVATE).getString("language", "en-IN") == "hi-IN") "HINDI" else "ENGLISH"
            setOnClickListener { chooseLanguage(this) }
        }
        root.addView(title)
        root.addView(status)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(questionInput)
        root.addView(send)
        root.addView(start)
        root.addView(stop)
        root.addView(key)
        root.addView(language)
        setContentView(root)
    }

    private fun startListening() {
        val apiKey = getSharedPreferences("neural", MODE_PRIVATE).getString("api_key", "")
        if (apiKey.isNullOrBlank()) {
            showApiKeyDialog()
            return
        }
        val needed = mutableListOf(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isNotEmpty()) {
            requestPermissions(missing.toTypedArray(), 41)
            return
        }
        startVoiceService()
    }

    private fun startVoiceService() {
        val intent = Intent(this, VoiceService::class.java).setAction(VoiceService.ACTION_START)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        status.text = "● Starting microphone…"
    }

    private fun stopListening() {
        stopService(Intent(this, VoiceService::class.java))
        status.text = "Listening stopped"
    }

    private fun chooseLanguage(button: Button) {
        val choices = arrayOf("English", "हिन्दी")
        AlertDialog.Builder(this)
            .setTitle("Speech language")
            .setItems(choices) { _, which ->
                val code = if (which == 1) "hi-IN" else "en-IN"
                getSharedPreferences("neural", MODE_PRIVATE).edit().putString("language", code).apply()
                button.text = "LANGUAGE: " + if (which == 1) "HINDI" else "ENGLISH"
                Toast.makeText(this, "Language saved. Restart listening to apply.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showApiKeyDialog() {
        val input = EditText(this).apply {
            hint = "Paste Gemini API key"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(getSharedPreferences("neural", MODE_PRIVATE).getString("api_key", ""))
        }
        AlertDialog.Builder(this)
            .setTitle("Gemini API key")
            .setMessage("The key is saved on this device. Never commit it to GitHub or share it.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                val value = input.text.toString().trim()
                if (value.isNotEmpty()) {
                    getSharedPreferences("neural", MODE_PRIVATE).edit().putString("api_key", value).apply()
                    Toast.makeText(this, "API key saved on this device", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Later", null)
            .show()
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter(VoiceService.ACTION_UPDATE)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(updates, filter, Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(updates, filter)
        receiverRegistered = true
    }

    override fun onPause() {
        if (receiverRegistered) {
            unregisterReceiver(updates)
            receiverRegistered = false
        }
        super.onPause()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
            startVoiceService()
        } else if (requestCode == 41) {
            status.text = "Microphone permission is required"
            Toast.makeText(this, "Please allow microphone permission", Toast.LENGTH_LONG).show()
        }
    }
}
