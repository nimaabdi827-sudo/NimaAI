package ai.nima.realestate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class OpenAIClient {
    private val http = OkHttpClient.Builder().callTimeout(75, TimeUnit.SECONDS).build()

    suspend fun createDrafts(apiKey: String, model: String, command: String, b: PropertyBrief): List<Draft> = withContext(Dispatchers.IO) {
        val prompt = """
            You are Nima AI, a Persian real-estate content assistant. Return ONLY valid JSON, no markdown.
            Create exactly five Persian drafts from the facts below. Never invent a feature.
            JSON schema: {"drafts":[{"type":"LISTING|POST|STORY|REEL|FLOW","title":"...","body":"..."}]}
            User request: $command
            District: ${b.district}; area: ${b.area}; rooms: ${b.rooms}; price: ${b.price}; highlights: ${b.highlights}; tone: ${b.tone}
            The FLOW body may be English and must request vertical 9:16 video using only supplied facts.
        """.trimIndent()
        val payload = JSONObject()
            .put("model", model)
            .put("input", prompt)
            .put("text", JSONObject().put("format", JSONObject().put("type", "json_object")))
        val request = Request.Builder()
            .url("https://api.openai.com/v1/responses")
            .header("Authorization", "Bearer $apiKey")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody("application/json".toMediaType()))
            .build()
        http.newCall(request).execute().use { response ->
            val raw = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw IllegalStateException(JSONObject(raw).optJSONObject("error")?.optString("message") ?: "خطای اتصال: ${response.code}")
            parseDrafts(extractOutputText(JSONObject(raw)))
        }
    }

    private fun extractOutputText(root: JSONObject): String {
        val output = root.getJSONArray("output")
        for (i in 0 until output.length()) {
            val content = output.getJSONObject(i).optJSONArray("content") ?: continue
            for (j in 0 until content.length()) {
                val item = content.getJSONObject(j)
                if (item.optString("type") == "output_text") return item.getString("text")
            }
        }
        error("پاسخ متنی دریافت نشد")
    }

    private fun parseDrafts(text: String): List<Draft> {
        val array = JSONObject(text).getJSONArray("drafts")
        return (0 until array.length()).map { i ->
            val d = array.getJSONObject(i)
            Draft(type = ContentType.valueOf(d.getString("type")), title = d.getString("title"), body = d.getString("body"))
        }
    }
}
