package ai.nima.realestate

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = ContentEngine()
    private val settings = SecureSettings(app)
    private val projects = ProjectStore(app)
    private val online = GeminiClient()
    var state by mutableStateOf(UiState(history = projects.load(), onlineMode = settings.hasApiKey()))
        private set

    fun command(value: String) { state = state.copy(command = value) }
    fun researchQuery(value: String) { state = state.copy(researchQuery = value) }
    fun research() {
        val query = state.researchQuery.trim()
        if (query.isBlank()) { state = state.copy(message = "سؤال تحقیق را بنویسید."); return }
        if (!settings.hasApiKey()) { state = state.copy(message = "برای تحقیق، کلید Gemini را در تنظیمات وارد کنید."); return }
        if (state.researchBusy) return
        state = state.copy(researchBusy = true, researchAnswer = "")
        viewModelScope.launch {
            runCatching { online.research(settings.apiKey, settings.model, query) }
                .onSuccess { state = state.copy(researchAnswer = it, researchBusy = false) }
                .onFailure {
                    state = state.copy(researchBusy = false, message =
                        if (it is IllegalStateException || it is IllegalArgumentException) it.message
                        else "پاسخ تحقیق قابل پردازش نبود؛ دوباره تلاش کنید.")
                }
        }
    }
    fun brief(value: PropertyBrief) { state = state.copy(brief = value) }
    fun files(values: List<Uri>) { state = state.copy(selectedFiles = values, message = "${values.size} فایل انتخاب شد") }
    fun generate() {
        state = state.copy(busy = true)
        if (!settings.hasApiKey()) {
            commitDrafts(engine.generate(state.command, state.brief), "خروجی آفلاین آماده شد؛ قبل از ارسال بررسی کنید")
            return
        }
        viewModelScope.launch {
            runCatching { online.createDrafts(settings.apiKey, settings.model, state.command, state.brief) }
                .onSuccess { commitDrafts(it, "خروجی هوشمند آماده شد؛ قبل از ارسال بررسی کنید") }
                .onFailure { commitDrafts(engine.generate(state.command, state.brief), "خروجی آفلاین ساخته شد: ${if (it is IllegalStateException || it is IllegalArgumentException) it.message else "پاسخ Gemini قابل پردازش نبود؛ دوباره تلاش کنید."}") }
        }
    }
    private fun commitDrafts(drafts: List<Draft>, message: String) {
        val project = SavedProject(System.currentTimeMillis(), state.brief.district.ifBlank { "بدون نام" }, System.currentTimeMillis(), drafts)
        val history = listOf(project) + state.history
        projects.save(history)
        state = state.copy(drafts = drafts, history = history, busy = false, message = message)
    }
    fun approve(id: Long) {
        val drafts = state.drafts.map { if (it.id == id) it.copy(approved = true) else it }
        state = state.copy(drafts = drafts)
    }
    fun openProject(project: SavedProject) { state = state.copy(drafts = project.drafts, brief = state.brief.copy(district = project.district), message = "پروژه باز شد") }
    fun saveSettings(key: String, model: String) {
        if (key.isNotBlank()) settings.apiKey = key
        settings.model = model.ifBlank { "gemini-3.5-flash-lite" }
        state = state.copy(onlineMode = settings.hasApiKey(), message = if (settings.hasApiKey()) "اتصال آنلاین فعال شد" else "حالت آفلاین فعال است")
    }
    fun clearKey() { settings.clearKey(); state = state.copy(onlineMode = false, message = "کلید پاک شد؛ حالت آفلاین فعال است") }
    fun currentModel() = settings.model
    fun dismissMessage() { state = state.copy(message = null) }
}
