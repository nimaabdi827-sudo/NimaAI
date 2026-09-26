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
    private val crm = CrmStore(app)
    private val initialCrm = crm.load()
    var state by mutableStateOf(UiState(history = projects.load(), onlineMode = settings.hasApiKey(), properties = initialCrm.properties, clients = initialCrm.clients, followUps = initialCrm.followUps))
        private set

    fun command(value: String) { state = state.copy(command = value) }
    fun brief(value: PropertyBrief) { state = state.copy(brief = value) }
    fun files(values: List<Uri>) { state = state.copy(selectedFiles = values, message = "${values.size} فایل انتخاب شد") }
    fun executeCommand() {
        val result = CrmCommands.run(state.command, CrmData(state.properties, state.clients, state.followUps))
        if (result != null) { state = state.copy(commandResult = result); return }
        if (state.command.contains("آگهی") || state.command.contains("پست") || state.command.contains("استوری") || state.command.contains("ریلز")) {
            generate(); return
        }
        state = state.copy(commandResult = "این فرمان را هنوز نمی‌توانم اجرا کنم. نمونه: «تعداد فایل‌ها»، «زمین لاهیجان را پیدا کن»، «مشتری نیما را پیدا کن»، «پیگیری‌های باز». برای ثبت فایل، از بخش فایلینگ استفاده کن.")
    }
    private fun persistCrm() = crm.save(CrmData(state.properties, state.clients, state.followUps))
    fun saveProperty(value: LandFile) {
        if (value.title.isBlank() || value.district.isBlank()) { state = state.copy(message = "عنوان و منطقهٔ زمین لازم است"); return }
        state = state.copy(properties = listOf(value) + state.properties.filterNot { it.id == value.id }, message = "فایل زمین ذخیره شد")
        persistCrm()
    }
    fun deleteProperty(id: Long) {
        state = state.copy(properties = state.properties.filterNot { it.id == id }, followUps = state.followUps.filterNot { it.propertyId == id }, message = "فایل حذف شد")
        persistCrm()
    }
    fun saveClient(value: ClientFile) {
        if (value.name.isBlank() || value.phone.isBlank()) { state = state.copy(message = "نام و شمارهٔ مشتری لازم است"); return }
        state = state.copy(clients = listOf(value) + state.clients.filterNot { it.id == value.id }, message = "مشتری ذخیره شد")
        persistCrm()
    }
    fun deleteClient(id: Long) {
        state = state.copy(clients = state.clients.filterNot { it.id == id }, followUps = state.followUps.filterNot { it.clientId == id }, message = "مشتری حذف شد")
        persistCrm()
    }
    fun saveFollowUp(value: FollowUp) {
        if (value.note.isBlank()) { state = state.copy(message = "متن پیگیری لازم است"); return }
        state = state.copy(followUps = listOf(value) + state.followUps.filterNot { it.id == value.id }, message = "پیگیری ذخیره شد")
        persistCrm()
    }
    fun markFollowUpDone(id: Long) {
        state = state.copy(followUps = state.followUps.map { if (it.id == id) it.copy(done = true) else it })
        persistCrm()
    }
    fun generate() {
        state = state.copy(busy = true)
        if (!settings.hasApiKey()) {
            commitDrafts(engine.generate(state.command, state.brief), "خروجی آفلاین آماده شد؛ قبل از ارسال بررسی کنید")
            return
        }
        viewModelScope.launch {
            runCatching { online.createDrafts(settings.apiKey, settings.model, state.command, state.brief) }
                .onSuccess { commitDrafts(it, "خروجی هوشمند آماده شد؛ قبل از ارسال بررسی کنید") }
                .onFailure { commitDrafts(engine.generate(state.command, state.brief), "اتصال آنلاین ناموفق بود؛ خروجی آفلاین ساخته شد: ${it.message}") }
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
