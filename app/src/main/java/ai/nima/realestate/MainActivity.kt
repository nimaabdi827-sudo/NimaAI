package ai.nima.realestate

import android.Manifest
import android.animation.ObjectAnimator
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.Locale

class MainActivity : ComponentActivity(), RecognitionListener {
    private lateinit var settings: SecureSettings
    private lateinit var status: TextView
    private lateinit var chat: TextView
    private lateinit var input: EditText
    private lateinit var mic: Button
    private lateinit var send: Button
    private lateinit var avatar: ImageView
    private lateinit var scroll: ScrollView
    private var pulse: ObjectAnimator? = null
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var voiceReady = false
    private var continuous = false
    private var listening = false
    private var busy = false
    private var foreground = false
    private var pendingImage: JSONObject? = null
    private var speechGeneration = 0
    private val handler = Handler(Looper.getMainLooper())
    private val history = mutableListOf<Pair<String, String>>()
    private val client = ConversationClient()
    private val gold = Color.rgb(228, 183, 102)
    private val blue = Color.rgb(111, 211, 242)
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startListening() else stopVoice("اجازهٔ میکروفن داده نشد؛ می‌توانی تایپ کنی.")
    }
    private val photo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    val mime = contentResolver.getType(uri).orEmpty()
                    require(mime in listOf("image/jpeg", "image/png", "image/webp")) { "عکس JPG، PNG یا WebP انتخاب کن." }
                    val bytes = contentResolver.openInputStream(uri)?.use { source ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        while (output.size() <= 8 * 1024 * 1024) {
                            val count = source.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                        }
                        output.toByteArray()
                    } ?: error("عکس خوانده نشد.")
                    require(bytes.size <= 8 * 1024 * 1024) { "حجم عکس باید کمتر از ۸ مگابایت باشد." }
                    JSONObject().put("mimeType", mime).put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP))
                }
                pendingImage = data
                status.text = "عکس آماده است؛ درخواستت را بنویس یا بگو."
            } catch (e: Exception) { if (e is CancellationException) throw e; status.text = e.message ?: "عکس باز نشد." }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.rgb(5, 13, 22)
        window.navigationBarColor = Color.rgb(5, 13, 22)
        settings = SecureSettings(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(4, 12, 22), Color.rgb(12, 28, 39)))
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(label("N I M A", 23f, gold), LinearLayout.LayoutParams(0, dp(46), 1f))
        header.addView(button("⚙") { openSettings() }, LinearLayout.LayoutParams(dp(55), dp(46)))
        root.addView(header)
        val stage = FrameLayout(this)
        avatar = ImageView(this).apply { setImageResource(R.drawable.nima_avatar); scaleType = ImageView.ScaleType.CENTER_CROP; contentDescription = "نیما؛ دستیار شخصی" }
        stage.addView(avatar, FrameLayout.LayoutParams(-1, -1))
        val shade = View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.TRANSPARENT, Color.rgb(5, 15, 25))) }
        stage.addView(shade, FrameLayout.LayoutParams(-1, dp(90), Gravity.BOTTOM))
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        status = label("آماده‌ام؛ از کجا شروع کنیم؟", 14f, blue).apply { gravity = Gravity.CENTER; setPadding(0, dp(7), 0, dp(7)) }
        root.addView(status)
        chat = label("", 15f, Color.WHITE).apply { setTextIsSelectable(true); setPadding(dp(12), dp(10), dp(12), dp(10)); textDirection = View.TEXT_DIRECTION_FIRST_STRONG; setLineSpacing(dp(3).toFloat(), 1f) }
        scroll = ScrollView(this).apply { background = panel(); addView(chat) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, dp(132)))
        input = EditText(this).apply {
            hint = "به نیما بگو…"; setHintTextColor(Color.LTGRAY); setTextColor(Color.WHITE); textSize = 16f
            maxLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = panel(); setPadding(dp(12), dp(8), dp(12), dp(8)); textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val controls = LinearLayout(this)
        mic = button("شروع گفتگو") { if (continuous) stopVoice("گفتگو متوقف شد.") else {
            if (!settings.hasApiKey()) { openSettings(); return@button }
            if (!voiceReady) { status.text = "صدای فارسی آماده نیست؛ تنظیمات صدا را بررسی کن."; openSettings(); return@button }
            continuous = true; mic.text = "توقف گفتگو"
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        } }
        send = button("ارسال") { submit(input.text.toString()) }
        controls.addView(mic, LinearLayout.LayoutParams(0, dp(52), 1.4f))
        controls.addView(send, LinearLayout.LayoutParams(0, dp(52), 1f))
        controls.addView(button("+") { stopVoice("انتخاب عکس"); photo.launch(arrayOf("image/jpeg", "image/png", "image/webp")) }, LinearLayout.LayoutParams(dp(48), dp(52)))
        root.addView(controls)
        setContentView(root)
        loadHistory()
        renderChat()
        tts = TextToSpeech(this) { result -> runOnUiThread {
            if (result == TextToSpeech.SUCCESS) {
                val supported = tts?.setLanguage(Locale.forLanguageTag("fa-IR")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                voiceReady = supported >= TextToSpeech.LANG_AVAILABLE
                if (!voiceReady) status.text = "صدای فارسی روی گوشی نصب نیست؛ از ⚙ تنظیم کن."
            } else status.text = "موتور صدا راه‌اندازی نشد؛ تایپ فعال است."
        } }
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { runOnUiThread { if (id == speechGeneration.toString()) { status.text = "نیما در حال صحبت…"; animateVoice() } } }
            override fun onDone(id: String?) { runOnUiThread { if (id == speechGeneration.toString()) { endAnimation(); if (continuous && foreground) handler.postDelayed({ startListening() }, 500) else status.text = "آماده‌ام." } } }
            @Deprecated("Platform callback") override fun onError(id: String?) { runOnUiThread { if (id == speechGeneration.toString()) stopVoice("پخش صدا ناموفق بود؛ پاسخ را بخوان.") } }
        })
    }

    private fun submit(raw: String) {
        val text = raw.trim()
        if (busy || text.isBlank()) return
        if (!settings.hasApiKey()) { stopVoice("ابتدا کلید Gemini را در ⚙ وارد کن."); openSettings(); return }
        listening = false; recognizer?.cancel()
        speechGeneration++; tts?.stop(); endAnimation()
        busy = true; send.isEnabled = false; input.setText(""); status.text = "دارم فکر می‌کنم…"
        val image = pendingImage
        val turn = text
        history.add("user" to turn); renderChat()
        lifecycleScope.launch {
            try {
                val answer = client.reply(settings.apiKey, settings.model, history.takeLast(20).dropWhile { it.first != "user" }, image)
                pendingImage = null
                history.add("model" to answer); persistHistory(); renderChat()
                status.text = "پاسخ آماده است."
                if (continuous && voiceReady && foreground) {
                    val result = tts?.speak(answer.take(3500), TextToSpeech.QUEUE_FLUSH, null, speechGeneration.toString())
                    if (result != TextToSpeech.SUCCESS) stopVoice("پخش صدای فارسی ممکن نشد.")
                }
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                if (history.lastOrNull() == ("user" to turn)) history.removeAt(history.lastIndex)
                input.setText(text)
                renderChat()
                stopVoice(if (e is IOException) "اینترنت یا دسترسی به Gemini برقرار نیست؛ دوباره ارسال کن." else e.message ?: "دریافت پاسخ ناموفق بود.")
            } finally { busy = false; send.isEnabled = true }
        }
    }

    private fun startListening() {
        if (!continuous || !foreground || busy || listening) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) { stopVoice("سرویس تشخیص گفتار روی گوشی موجود نیست؛ تایپ فعال است."); return }
        if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(this).also { it.setRecognitionListener(this) }
        try {
            listening = true
            recognizer?.startListening(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            })
            status.text = "گوش می‌دهم…"
        } catch (_: Exception) { stopVoice("میکروفن راه‌اندازی نشد؛ دوباره امتحان کن.") }
    }

    private fun stopVoice(message: String) {
        continuous = false; listening = false; speechGeneration++
        handler.removeCallbacksAndMessages(null); recognizer?.cancel(); tts?.stop(); endAnimation()
        if (::mic.isInitialized) mic.text = "شروع گفتگو"
        if (::status.isInitialized) status.text = message
    }
    override fun onReadyForSpeech(params: Bundle?) { if (continuous) status.text = "گوش می‌دهم…" }
    override fun onBeginningOfSpeech() { status.text = "دارم می‌شنوم…" }
    override fun onRmsChanged(rmsdB: Float) {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() { status.text = "در حال تشخیص گفتار…" }
    override fun onError(error: Int) {
        if (!continuous || !listening) return
        listening = false
        stopVoice(when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "صدایی تشخیص ندادم؛ برای ادامه دوباره شروع گفتگو را بزن."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "اجازهٔ میکروفن لازم است."
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "اینترنت تشخیص گفتار قطع است."
            else -> "تشخیص صدا متوقف شد ($error)؛ دوباره شروع کن."
        })
    }
    override fun onResults(results: Bundle?) {
        listening = false
        if (!continuous) return
        val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
        if (text.isNullOrBlank()) stopVoice("متنی تشخیص ندادم؛ دوباره شروع کن.") else submit(text)
    }
    override fun onPartialResults(results: Bundle?) { if (continuous) results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { status.text = it } }
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private fun openSettings() {
        stopVoice("تنظیمات")
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val key = EditText(this).apply { hint = if (settings.hasApiKey()) "کلید ذخیره شده؛ برای تعویض وارد کن" else "Gemini API key"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; setSingleLine(true) }
        val model = EditText(this).apply { hint = "نام مدل Gemini"; setText(settings.model); setSingleLine(true) }
        form.addView(key); form.addView(model)
        form.addView(TextView(this).apply { text = "متن و عکس انتخابی برای پاسخ به Gemini فرستاده می‌شوند. صدای فارسی از موتور گفتار گوشی پخش می‌شود. چهره فعلاً ثابت است و نور آن هنگام صحبت حرکت می‌کند." })
        form.addView(Button(this).apply { text = "تنظیم صدای فارسی"; setOnClickListener { try { startActivity(Intent("com.android.settings.TTS_SETTINGS")) } catch (_: Exception) { status.text = "تنظیمات گوشی ← Text-to-speech را باز کن." } } })
        form.addView(Button(this).apply { text = "تست صدا"; setOnClickListener {
            val supported = tts?.setLanguage(Locale.forLanguageTag("fa-IR")) ?: TextToSpeech.LANG_NOT_SUPPORTED
            voiceReady = supported >= TextToSpeech.LANG_AVAILABLE
            if (voiceReady) tts?.speak("سلام، من نیما هستم. آماده‌ام با تو صحبت کنم.", TextToSpeech.QUEUE_FLUSH, null, "test")
            else Toast.makeText(this@MainActivity, "صدای فارسی نصب نیست.", Toast.LENGTH_LONG).show()
        } })
        form.addView(Button(this).apply { text = "پاک کردن گفتگو"; setOnClickListener {
            if (busy) { Toast.makeText(this@MainActivity, "پس از دریافت پاسخ پاک کن.", Toast.LENGTH_SHORT).show(); return@setOnClickListener }
            AlertDialog.Builder(this@MainActivity).setMessage("گفتگوی ذخیره‌شده پاک شود؟").setNegativeButton("انصراف", null).setPositiveButton("پاک کن") { _, _ -> history.clear(); pendingImage = null; persistHistory(); renderChat() }.show()
        } })
        AlertDialog.Builder(this).setTitle("تنظیمات نیما · 0.7.0").setView(form).setNegativeButton("بستن", null)
            .setPositiveButton("ذخیره") { _, _ ->
                val chosen = model.text.toString().trim().removePrefix("models/")
                if (!chosen.matches(Regex("[A-Za-z0-9._-]+"))) { status.text = "نام مدل معتبر نیست."; return@setPositiveButton }
                if (key.text.isNotBlank()) settings.apiKey = key.text.toString()
                settings.model = chosen
                status.text = if (settings.hasApiKey()) "ذخیره شد؛ اتصال با اولین پیام بررسی می‌شود." else "برای پاسخ هوشمند، کلید Gemini لازم است."
            }.show()
    }
    private fun persistHistory() {
        val array = JSONArray()
        history.takeLast(40).forEach { (role, text) -> array.put(JSONObject().put("role", role).put("text", text)) }
        runCatching { openFileOutput("conversation.json", MODE_PRIVATE).use { it.write(array.toString().toByteArray()) } }
    }
    private fun loadHistory() { runCatching {
        val array = JSONArray(openFileInput("conversation.json").bufferedReader().use { it.readText() })
        for (i in 0 until array.length()) { val row = array.getJSONObject(i); history.add(row.getString("role") to row.getString("text")) }
    } }
    private fun renderChat() {
        chat.text = if (history.isEmpty()) "سلام، من نیما هستم. با دکمهٔ شروع گفتگو حرف بزن یا درخواستت را تایپ کن." else history.takeLast(10).joinToString("\n\n") { (role, text) -> "${if (role == "user") "تو" else "نیما"}: $text" }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }
    private fun animateVoice() { pulse?.cancel(); pulse = ObjectAnimator.ofFloat(avatar, "alpha", 1f, 0.78f, 1f).apply { duration = 1100; repeatCount = ObjectAnimator.INFINITE; start() } }
    private fun endAnimation() { pulse?.cancel(); avatar.alpha = 1f }
    private fun label(value: String, size: Float, color: Int) = TextView(this).apply { text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL }
    private fun button(value: String, action: () -> Unit) = Button(this).apply { text = value; textSize = 13f; isAllCaps = false; setTextColor(gold); setOnClickListener { action() }; backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(17, 37, 50)) }
    private fun panel() = GradientDrawable().apply { setColor(Color.rgb(14, 30, 43)); cornerRadius = dp(14).toFloat(); setStroke(dp(1), Color.rgb(40, 68, 80)) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    override fun onResume() { super.onResume(); foreground = true }
    override fun onPause() { foreground = false; stopVoice("گفتگو متوقف است؛ برای ادامه شروع گفتگو را بزن."); super.onPause() }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); recognizer?.destroy(); tts?.shutdown(); pulse?.cancel(); super.onDestroy() }
}
