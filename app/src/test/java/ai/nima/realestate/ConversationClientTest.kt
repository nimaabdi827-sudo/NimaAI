package ai.nima.realestate

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.Base64

class ConversationClientTest {
    private fun user(text: String) = JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text)))
    @Test fun executesActionThenWaitsForToolResultBeforeAnswer() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"role":"model","parts":[{"thoughtSignature":"preserve-me","functionCall":{"name":"save_note","args":{"text":"یادداشت مهم"}}}]}}]}"""))
            server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"role":"model","parts":[{"text":"یادداشت ذخیره شد"}]}}]}"""))
            val client = ConversationClient(server.url("/").toString())
            var saved = ""
            val answer = client.reply("test-not-a-secret", "test-model", listOf(user("یادداشت کن")), false) { name, args ->
                assertEquals("save_note", name); saved = args.getString("text"); JSONObject().put("saved", true)
            }
            assertEquals("یادداشت مهم", saved)
            assertEquals("یادداشت ذخیره شد", answer.text)
            val first = server.takeRequest()
            assertEquals("test-not-a-secret", first.getHeader("x-goog-api-key"))
            assertFalse(first.path.orEmpty().contains("test-not-a-secret"))
            val second = JSONObject(server.takeRequest().body.readUtf8()).getJSONArray("contents")
            assertEquals("preserve-me", second.getJSONObject(1).getJSONArray("parts").getJSONObject(0).getString("thoughtSignature"))
            assertTrue(second.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getJSONObject("functionResponse").getJSONObject("response").getBoolean("saved"))
        } finally { server.shutdown() }
    }
    @Test fun researchKeepsSourcesAndSearchSuggestions() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            server.enqueue(MockResponse().setBody("""{"candidates":[{"content":{"parts":[{"text":"نتیجه"}]},"groundingMetadata":{"groundingChunks":[{"web":{"title":"منبع رسمی","uri":"https://example.org"}}],"searchEntryPoint":{"renderedContent":"<div>Search</div>"}}}]}"""))
            val answer = ConversationClient(server.url("/").toString()).reply("test", "model", listOf(user("تحقیق کن")), true) { _, _ -> error("No local action expected") }
            assertEquals("https://example.org", answer.sources.single().second)
            assertTrue(answer.searchHtml.contains("Search"))
            assertTrue(JSONObject(server.takeRequest().body.readUtf8()).getJSONArray("tools").getJSONObject(0).has("google_search"))
        } finally { server.shutdown() }
    }
    @Test fun cloudPersianSpeechUsesAudioBytesNotTextFallback() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            val wav = SpeechPlayer.wav(ByteArray(480), 24000)
            val json = JSONObject().put("steps", JSONArray().put(JSONObject().put("type", "model_output").put("content", JSONArray().put(JSONObject().put("type", "audio").put("data", Base64.getEncoder().encodeToString(wav)).put("mime_type", "audio/wav")))))
            server.enqueue(MockResponse().setBody(json.toString()))
            val result = ConversationClient(server.url("/").toString()).speech("test", "gemini-3.8-flash-tts", "سلام نیما")
            assertArrayEquals(wav, result.bytes)
            val request = server.takeRequest()
            assertEquals("/interactions", request.path)
            val payload = JSONObject(request.body.readUtf8())
            assertFalse(payload.getBoolean("store"))
            assertEquals("سلام نیما", payload.getJSONArray("input").getJSONObject(0).getJSONArray("content").getJSONObject(0).getString("text"))
        } finally { server.shutdown() }
    }
    @Test fun quotaFailureCannotBecomeCannedSuccess() = runBlocking {
        val server = MockWebServer(); server.start()
        try {
            server.enqueue(MockResponse().setResponseCode(429).setBody("{}"))
            try {
                ConversationClient(server.url("/").toString()).reply("test", "model", listOf(user("سلام")), false) { _, _ -> error("No tools") }
                fail("Expected quota failure")
            } catch (e: IOException) { assertTrue(e.message.orEmpty().contains("سهمیه")) }
        } finally { server.shutdown() }
    }
}
