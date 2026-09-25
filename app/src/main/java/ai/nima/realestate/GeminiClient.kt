package ai.nima.realestate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

class GeminiClient {
    private val http = OkHttpClient.Builder().callTimeout(75, TimeUnit.SECONDS).build()

    suspend fun createDrafts(apiKey: String, model: String, command: String, b: PropertyBrief): List<Draft> = withContext(Dispatchers.IO) {
        val prompt = """
            You are Nima AI, a Persian real-estate assistant focused on land parcels, not apartments.
            Return only valid JSON: {"drafts":[{"type":"LISTING|POST|STORY|REEL|FLOW","title":"...","body":"..."}]}.
            Create exactly one of each type, in Persian except FLOW may be English.
            Never invent property features, prices, location, permits, ownership or legal status.
            User request: $command
            Location: ${b.district}; area: ${b.area}; price: ${b.price}; highlights: ${b.highlights}; tone: ${b.tone}
            FLOW must describe a vertical 9:16 video using only supplied facts.
        """.trimIndent()
        val payload = JSONObject()
            .put("contents", org.json.JSONArray().put(JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))
        val safeModel = model.takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) }
            ?: throw IllegalArgumentException("نام مدل معتبر نیست.")
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        try {
            http.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException(when (response.code) {
                    400 -> "درخواست پذیرفته نشد؛ نام مدل را بررسی کنید."
                    401, 403 -> "کلید Gemini معتبر نیست یا دسترسی ندارد؛ تنظیمات را بررسی کنید."
                    404 -> "مدل انتخاب‌شده در دسترس نیست؛ نام مدل را بررسی کنید."
                    429 -> "سهمیه یا محدودیت درخواست Gemini پر شده است؛ کمی بعد دوباره تلاش کنید."
                    in 500..599 -> "سرویس Gemini موقتاً در دسترس نیست؛ بعداً تلاش کنید."
                    else -> "ارتباط با Gemini برقرار نشد (کد ${response.code})."
                })
                val root = JSONObject(raw)
                val candidates = root.optJSONArray("candidates")
                val parts = candidates?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                val text = (0 until (parts?.length() ?: 0)).joinToString("") { parts!!.optJSONObject(it)?.optString("text").orEmpty() }
                if (text.isBlank()) throw IllegalStateException("پاسخی دریافت نشد؛ درخواست را تغییر دهید و دوباره تلاش کنید.")
                val drafts = JSONObject(text).getJSONArray("drafts")
                (0 until drafts.length()).map { i ->
                    val d = drafts.getJSONObject(i)
                    Draft(type = ContentType.valueOf(d.getString("type")), title = d.getString("title"), body = d.getString("body"))
                }
            }
        } catch (e: IOException) {
            throw IllegalStateException("اتصال اینترنت برقرار نیست یا زمان پاسخ به پایان رسید.", e)
        }
    }

    suspend fun research(apiKey: String, model: String, question: String): String = withContext(Dispatchers.IO) {
        val safeModel = model.takeIf { it.matches(Regex("[A-Za-z0-9._-]+")) }
            ?: throw IllegalArgumentException("نام مدل معتبر نیست.")
        val prompt = """
            به فارسی و به‌صورت روشن به سؤال کاربر پاسخ بده. اگر پاسخ را نمی‌دانی، صریح بگو.
            به جست‌وجوی زندهٔ وب دسترسی نداری؛ برای خبر، قیمت، قانون، آمار یا هر موضوعی
            که ممکن است تغییر کرده باشد، ادعای به‌روز بودن یا منبع ساختگی نکن.
            پرسش: ${question.take(2000)}
        """.trimIndent()
        val payload = JSONObject().put("contents", org.json.JSONArray().put(
            JSONObject().put("parts", org.json.JSONArray().put(JSONObject().put("text", prompt)))))
        val request = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$safeModel:generateContent")
            .header("x-goog-api-key", apiKey)
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        try {
            http.newCall(request).execute().use { response ->
                val raw = response.body?.string().orEmpty()
                if (!response.isSuccessful) throw IllegalStateException(when (response.code) {
                    401, 403 -> "کلید Gemini معتبر نیست یا دسترسی ندارد."
                    404 -> "مدل انتخاب‌شده در دسترس نیست."
                    429 -> "سهمیهٔ Gemini پر شده است؛ بعداً دوباره تلاش کنید."
                    in 500..599 -> "سرویس Gemini موقتاً در دسترس نیست."
                    else -> "درخواست تحقیق انجام نشد (کد ${response.code})."
                })
                val parts = JSONObject(raw).optJSONArray("candidates")
                    ?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
                val answer = (0 until (parts?.length() ?: 0)).joinToString("") {
                    parts!!.optJSONObject(it)?.optString("text").orEmpty()
                }.trim()
                if (answer.isBlank()) throw IllegalStateException("پاسخی دریافت نشد؛ سؤال را تغییر دهید.")
                answer
            }
        } catch (e: IOException) {
            throw IllegalStateException("اتصال اینترنت برقرار نیست یا زمان پاسخ به پایان رسید.", e)
        }
    }
}
