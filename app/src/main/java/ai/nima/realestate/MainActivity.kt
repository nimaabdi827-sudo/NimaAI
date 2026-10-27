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
import kotlinx.coroutines.Job
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.os.Build
import android.text.method.LinkMovementMethod
import androidx.core.text.HtmlCompat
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
    private lateinit var player: SpeechPlayer
    private lateinit var halo: NeuralGlowView
    private lateinit var sourcesButton: Button
    private var lastAnswer: AgentAnswer? = null
    private var voiceJob: Job? = null
    private var notificationContinuation: kotlinx.coroutines.CancellableContinuation<Boolean>? = null
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationContinuation?.let { if (it.isActive) it.resume(granted) }; notificationContinuation = null
    }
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
        if (granted) { continuous = true; mic.text = "توقف گفتگو"; startListening() } else stopVoice("اجازهٔ میکروفن داده نشد؛ می‌توانی تایپ کنی.")
    }
    private val photo = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) lifecycleScope.launch {
            try {
                val data = withContext(Dispatchers.IO) {
                    val mime = contentResolver.getType(uri).orEmpty()
                    require(mime in listOf("image/jpeg", "image/png", "image/webp", "application/pdf")) { "عکس یا PDF انتخاب کن." }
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
                status.text = "فایل آماده است؛ درخواستت را بنویس یا بگو."
            } catch (e: Exception) { if (e is CancellationException) throw e; status.text = e.message ?: "عکس باز نشد." }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        window.statusBarColor = Color.rgb(5, 13, 22)
        window.navigationBarColor = Color.rgb(5, 13, 22)
        settings = SecureSettings(this)
        player = SpeechPlayer(this)
        window.decorView.systemUiVisibility = 0
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(12))
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(Color.rgb(4, 12, 22), Color.rgb(12, 28, 39)))
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(dp(16) + insets.systemWindowInsetLeft, dp(8) + insets.systemWindowInsetTop, dp(16) + insets.systemWindowInsetRight, dp(12) + insets.systemWindowInsetBottom)
            insets.consumeSystemWindowInsets()
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(ImageView(this).apply { setImageResource(R.drawable.nima_logo); contentDescription = "لوگوی نیما"; tag = "nima_logo" }, LinearLayout.LayoutParams(dp(42), dp(42)).apply { marginEnd = dp(10) })
        header.addView(label("N I M A", 23f, gold), LinearLayout.LayoutParams(0, dp(46), 1f))
        header.addView(button("⚙") { openSettings() }, LinearLayout.LayoutParams(dp(55), dp(46)))
        root.addView(header)
        val stage = FrameLayout(this)
        avatar = ImageView(this).apply { tag = "nima_avatar"; setImageResource(R.drawable.nima_avatar); scaleType = ImageView.ScaleType.CENTER_CROP; contentDescription = "نیما؛ دستیار شخصی" }
        stage.addView(avatar, FrameLayout.LayoutParams(-1, -1))
        halo = NeuralGlowView(this)
        stage.addView(halo, FrameLayout.LayoutParams(-1, -1))
        val shade = View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.TRANSPARENT, Color.rgb(5, 15, 25))) }
        stage.addView(shade, FrameLayout.LayoutParams(-1, dp(90), Gravity.BOTTOM))
        root.addView(stage, LinearLayout.LayoutParams(-1, 0, 1f))
        status = label(if (settings.hasApiKey()) "صدای فارسی آنلاین · از کجا شروع کنیم؟" else "برای شروع، کلید Gemini را یک‌بار در ⚙ وارد کن.", 14f, blue).apply { gravity = Gravity.CENTER; setPadding(0, dp(7), 0, dp(7)) }
        root.addView(status)
        chat = label("", 15f, Color.WHITE).apply { setTextIsSelectable(true); setPadding(dp(12), dp(10), dp(12), dp(10)); textDirection = View.TEXT_DIRECTION_FIRST_STRONG; setLineSpacing(dp(3).toFloat(), 1f) }
        scroll = ScrollView(this).apply { background = panel(); addView(chat) }
        root.addView(scroll, LinearLayout.LayoutParams(-1, dp(105)))
        sourcesButton = button("منابع پاسخ") { showSources() }.apply { visibility = View.GONE }
        root.addView(sourcesButton, LinearLayout.LayoutParams(-1, dp(38)))
        input = EditText(this).apply {
            tag = "nima_input"; hint = "به نیما بگو…"; setHintTextColor(Color.LTGRAY); setTextColor(Color.WHITE); textSize = 16f
            maxLines = 3; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            background = panel(); setPadding(dp(12), dp(8), dp(12), dp(8)); textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        val controls = LinearLayout(this)
        mic = button("شروع گفتگو") { if (continuous) stopVoice("گفتگو متوقف شد.") else {
            if (!settings.hasApiKey()) { openSettings(); return@button }
            continuous = true; mic.text = "توقف گفتگو"
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startListening()
            else permission.launch(Manifest.permission.RECORD_AUDIO)
        } }
        mic.tag = "nima_voice"
        send = button("ارسال") { submit(input.text.toString()) }.apply { tag = "nima_send" }
        controls.addView(mic, LinearLayout.LayoutParams(0, dp(52), 1.4f))
        controls.addView(send, LinearLayout.LayoutParams(0, dp(52), 1f))
        controls.addView(button("+") { if (!busy) { stopVoice("انتخاب فایل"); photo.launch(arrayOf("image/jpeg", "image/png", "image/webp", "application/pdf")) } }, LinearLayout.LayoutParams(dp(48), dp(52)))
        root.addView(controls)
        setContentView(root)
        loadHistory()
        renderChat()
        tts = TextToSpeech(this) { result -> runOnUiThread {
            if (result == TextToSpeech.SUCCESS) {
                val supported = tts?.setLanguage(Locale.forLanguageTag("fa-IR")) ?: TextToSpeech.LANG_NOT_SUPPORTED
                voiceReady = supported >= TextToSpeech.LANG_AVAILABLE

            }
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
        voiceJob?.cancel(); speechGeneration++; player.stop(); tts?.stop(); endAnimation()
        busy = true; send.isEnabled = false; input.setText(""); status.text = "دارم انجام می‌دهم…"
        val image = pendingImage
        history.add("user" to text); renderChat()
        lifecycleScope.launch {
            try {
                val messages = history.takeLast(20).dropWhile { it.first != "user" }.map { (role, value) ->
                    JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", value)))
                }
                if (image != null) messages.last().getJSONArray("parts").put(JSONObject().put("inlineData", image))
                val research = Regex("تحقیق|جستجو|جست‌وجو|بگرد|سرچ|قیمت.*(امروز|الان)|اخبار|search|research", RegexOption.IGNORE_CASE).containsMatchIn(text)
                val answer = client.reply(settings.apiKey, settings.model, messages, research) { name, args -> executeAction(name, args, text) }
                if (pendingImage === image) pendingImage = null
                lastAnswer = answer
                sourcesButton.visibility = if (answer.sources.isNotEmpty() || answer.searchHtml.isNotEmpty()) View.VISIBLE else View.GONE
                history.add("model" to answer.text); persistHistory(); renderChat()
                status.text = "انجام شد."
                if (continuous && foreground) speakAnswer(answer.text)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                // Do not silently resubmit a failed turn: an earlier tool may already have succeeded.
                history.add("model" to ("درخواست کامل نشد: " + (e.message ?: "خطای ارتباط")))
                persistHistory(); renderChat()
                stopVoice(e.message ?: "دریافت پاسخ ناموفق بود.")
            } finally { busy = false; send.isEnabled = true }
        }
    }

    private suspend fun executeAction(name: String, args: JSONObject, userText: String): JSONObject = withContext(Dispatchers.Main) {
        try {
            val actions = LocalActions(this@MainActivity)
            fun explicit(pattern: String) = require(Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(userText)) { "برای این کار درخواست صریح کاربر لازم است." }
            when (name) {
                "save_note" -> { explicit("یادداشت|ذخیره|یادت|ثبت|بسپار|save|remember"); withContext(Dispatchers.IO) { actions.saveNote(args.getString("text")) } }
                "list_notes" -> withContext(Dispatchers.IO) { JSONObject().put("notes", actions.notes()) }
                "list_reminders" -> withContext(Dispatchers.IO) { JSONObject().put("reminders", actions.reminders()) }
                "set_reminder" -> {
                    explicit("یادآور|یاداور|یادم|خبرم|remind")
                    if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        val granted = suspendCancellableCoroutine<Boolean> { continuation -> notificationContinuation = continuation; notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) }
                        require(granted) { "اجازهٔ اعلان داده نشد؛ یادآوری ثبت نشده است." }
                    }
                    withContext(Dispatchers.IO) { actions.schedule(args.getString("title"), args.getString("at")) }
                }
                "share_text" -> {
                    explicit("ارسال|بفرست|اشتراک|خروجی|share|send|export")
                    check(foreground) { "برای اشتراک‌گذاری برنامه باید باز باشد." }
                    val text = args.getString("text")
                    startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "اشتراک‌گذاری متن نیما"))
                    JSONObject().put("chooser_opened", true).put("sent", false)
                }
                else -> JSONObject().put("error", "ابزار ناشناخته است؛ اجرا نشد.")
            }
        } catch (e: Exception) { if (e is CancellationException) throw e; JSONObject().put("error", e.message ?: "اجرا نشد.") }
    }

    private fun speakAnswer(text: String, test: Boolean = false, result: ((String) -> Unit)? = null) {
        voiceJob?.cancel(); player.stop(); tts?.stop()
        val generation = ++speechGeneration
        voiceJob = lifecycleScope.launch {
            try {
                status.text = "در حال آماده‌کردن صدای فارسی…"
                val chunks = text.replace(Regex("https?://\\S+"), "").replace("*", "").chunked(800).take(8)
                for (chunk in chunks) {
                    val audio = client.speech(settings.apiKey, settings.speechModel, chunk)
                    if (generation != speechGeneration || !foreground || (!test && !continuous)) return@launch
                    status.text = "نیما در حال صحبت…"; animateVoice()
                    suspendCancellableCoroutine<Unit> { continuation ->
                        player.play(audio, { if (continuation.isActive) continuation.resume(Unit) }, { if (continuation.isActive) continuation.cancel(IOException("فایل صوتی پخش نشد.")) })
                        continuation.invokeOnCancellation { handler.post { player.stop() } }
                    }
                }
                endAnimation()
                result?.invoke("اتصال و پخش صدای فارسی موفق بود.")
                if (continuous && foreground) handler.postDelayed({ startListening() }, 600) else status.text = "آماده‌ام."
            } catch (e: Exception) {
                if (e is CancellationException) { if (generation == speechGeneration && e.cause is IOException) stopVoice("پخش صدا ناموفق بود."); throw e }
                endAnimation()
                if (voiceReady && foreground) {
                    status.text = "صدای آنلاین در دسترس نیست؛ پخش با صدای فارسی گوشی."
                    tts?.speak(text.take(3500), TextToSpeech.QUEUE_FLUSH, null, generation.toString())
                    result?.invoke("صدای آنلاین ناموفق بود؛ صدای گوشی استفاده شد: ${e.message}")
                } else {
                    stopVoice("صدای فارسی دریافت نشد: ${e.message}")
                    result?.invoke("صدای فارسی دریافت نشد: ${e.message}")
                }
            }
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
        handler.removeCallbacksAndMessages(null); voiceJob?.cancel(); if (::player.isInitialized) player.stop(); recognizer?.cancel(); tts?.stop(); endAnimation()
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
        if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) {
            status.text = "گوش می‌دهم؛ هر وقت آماده‌ای صحبت کن."
            handler.postDelayed({ startListening() }, 1000)
            return
        }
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
        val form = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), dp(12)) }
        val key = EditText(this).apply { hint = if (settings.hasApiKey()) "کلید ذخیره شده؛ برای تعویض وارد کن" else "Gemini API key"; inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD; setSingleLine(true) }
        val model = EditText(this).apply { hint = "مدل گفتگو"; setText(settings.model); setSingleLine(true) }
        val speechModel = EditText(this).apply { hint = "مدل صدای فارسی"; setText(settings.speechModel); setSingleLine(true) }
        val notice = TextView(this).apply { text = "متن، صدای تولیدی و فایل انتخابی با Gemini پردازش می‌شوند. یادداشت‌ها و یادآوری‌ها روی همین گوشی ذخیره می‌شوند." }
        form.addView(key); form.addView(model); form.addView(speechModel); form.addView(notice)
        fun save(): Boolean {
            val m = model.text.toString().trim().removePrefix("models/")
            val v = speechModel.text.toString().trim().removePrefix("models/")
            if (!m.matches(Regex("[A-Za-z0-9._-]+")) || !v.matches(Regex("[A-Za-z0-9._-]+"))) { notice.text = "نام مدل معتبر نیست."; return false }
            if (key.text.isNotBlank()) { settings.apiKey = key.text.toString(); key.setText("") }
            settings.model = m; settings.speechModel = v
            return settings.hasApiKey()
        }
        form.addView(Button(this).apply { text = "مدل‌های قابل دسترس حساب"; setOnClickListener {
            if (!save()) { notice.text = "ابتدا کلید را وارد کن."; return@setOnClickListener }
            isEnabled = false; notice.text = "در حال بررسی حساب…"
            lifecycleScope.launch {
                try {
                    val models = client.models(settings.apiKey)
                    check(models.isNotEmpty()) { "مدلی برای گفتگو یافت نشد." }
                    AlertDialog.Builder(this@MainActivity).setTitle("انتخاب مدل گفتگو").setItems(models.toTypedArray()) { _, index -> model.setText(models[index]) }.show()
                    notice.text = "مدل‌های قابل دسترس دریافت شدند."
                } catch (e: Exception) { if (e is CancellationException) throw e; notice.text = e.message } finally { isEnabled = true }
            }
        } })
        form.addView(Button(this).apply { text = "بررسی اتصال و صدای فارسی"; setOnClickListener {
            if (!save()) { notice.text = "ابتدا کلید را وارد کن."; return@setOnClickListener }
            notice.text = "در حال بررسی…"; isEnabled = false
            lifecycleScope.launch {
                try {
                    client.reply(settings.apiKey, settings.model, listOf(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", "فقط بگو سلام")))), false) { _, _ -> JSONObject().put("error", "آزمون اتصال اجازهٔ اجرای ابزار ندارد.") }
                    speakAnswer("سلام، من نیما هستم. آماده‌ام با تو فارسی صحبت کنم.", true) { message -> notice.text = message; isEnabled = true }
                } catch (e: Exception) { if (e is CancellationException) throw e; notice.text = e.message; isEnabled = true }
            }
        } })
        form.addView(Button(this).apply { text = "پاک کردن گفتگو"; setOnClickListener {
            if (busy) { notice.text = "پس از دریافت پاسخ پاک کن."; return@setOnClickListener }
            AlertDialog.Builder(this@MainActivity).setMessage("گفتگوی ذخیره‌شده پاک شود؟").setNegativeButton("انصراف", null).setPositiveButton("پاک کن") { _, _ -> history.clear(); pendingImage = null; lastAnswer = null; sourcesButton.visibility = View.GONE; persistHistory(); renderChat() }.show()
        } })
        AlertDialog.Builder(this).setTitle("نیما · تنظیمات").setView(ScrollView(this).apply { addView(form) }).setNegativeButton("بستن", null)
            .setPositiveButton("ذخیره") { _, _ -> status.text = if (save()) "ذخیره شد." else "برای پاسخ هوشمند، کلید Gemini لازم است." }.show()
    }
    private fun showSources() {
        val answer = lastAnswer ?: return
        val column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(8), dp(16), dp(8)) }
        answer.sources.forEach { (title, url) -> column.addView(Button(this).apply { text = title.ifBlank { url }; isAllCaps = false; setOnClickListener { runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) } } }) }
        if (answer.searchHtml.isNotBlank()) {
            val web = WebView(this).apply {
                settings.javaScriptEnabled = false; settings.allowFileAccess = false; settings.allowContentAccess = false
                webViewClient = object : WebViewClient() {
                    @Deprecated("Platform callback") override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
                        if (url?.startsWith("https://") == true) runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                        return true
                    }
                }
                loadDataWithBaseURL("https://www.google.com", answer.searchHtml, "text/html", "UTF-8", null)
            }
            column.addView(web, LinearLayout.LayoutParams(-1, dp(160)))
        }
        AlertDialog.Builder(this).setTitle("منابع و پیشنهادهای جستجو").setView(ScrollView(this).apply { addView(column) }).setPositiveButton("بستن", null).show()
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
    private fun animateVoice() { if (::halo.isInitialized) halo.active = true }
    private fun endAnimation() { if (::halo.isInitialized) halo.active = false }
    private fun label(value: String, size: Float, color: Int) = TextView(this).apply { text = value; textSize = size; setTextColor(color); gravity = Gravity.CENTER_VERTICAL }
    private fun button(value: String, action: () -> Unit) = Button(this).apply { text = value; textSize = 13f; isAllCaps = false; setTextColor(gold); setOnClickListener { action() }; backgroundTintList = android.content.res.ColorStateList.valueOf(Color.rgb(17, 37, 50)) }
    private fun panel() = GradientDrawable().apply { setColor(Color.rgb(14, 30, 43)); cornerRadius = dp(14).toFloat(); setStroke(dp(1), Color.rgb(40, 68, 80)) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    override fun onResume() { super.onResume(); foreground = true }
    override fun onPause() { foreground = false; stopVoice("گفتگو متوقف است؛ برای ادامه شروع گفتگو را بزن."); super.onPause() }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null); recognizer?.destroy(); tts?.shutdown(); if (::player.isInitialized) player.stop(); notificationContinuation?.cancel(); super.onDestroy() }
}

