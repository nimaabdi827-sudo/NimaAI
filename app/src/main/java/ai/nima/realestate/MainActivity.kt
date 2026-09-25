package ai.nima.realestate

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.lifecycle.viewmodel.compose.viewModel

private val Navy = Color(0xFF15213A)
private val Gold = Color(0xFFD8A84E)
private val Bg = Color(0xFFF7F8FC)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = lightColorScheme(primary = Navy, secondary = Gold, background = Bg)) { NimaApp() } }
    }
}

@Composable fun NimaApp(vm: MainViewModel = viewModel()) {
    val s = vm.state
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var pendingCommand by remember { mutableStateOf<ContactCommand?>(null) }
    var matches by remember { mutableStateOf<List<PhoneContact>>(emptyList()) }
    var contactNotice by remember { mutableStateOf<String?>(null) }
    var pendingCall by remember { mutableStateOf<PhoneContact?>(null) }
    fun placeCall(contact: PhoneContact) {
        try { context.startActivity(Intent(Intent.ACTION_CALL, Uri.parse("tel:${contact.number}"))) }
        catch (_: Exception) { contactNotice = "تماس ممکن نشد. شماره را بررسی کن." }
    }
    val callPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        pendingCall?.let { if (granted) placeCall(it) else contactNotice = "برای تماس، اجازهٔ تماس تلفنی را فعال کن." }
        pendingCall = null
    }
    fun selectContact(contact: PhoneContact) {
        when (val command = pendingCommand) {
            null -> Unit
            else -> when (command.action) {
                ContactCommand.Action.FIND -> contactNotice = "${contact.name}: ${contact.number}"
                ContactCommand.Action.CALL -> {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) placeCall(contact)
                    else { pendingCall = contact; callPermission.launch(Manifest.permission.CALL_PHONE) }
                }
                ContactCommand.Action.TEXT -> try {
                    context.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(contact.number)}")).apply {
                        putExtra("sms_body", command.message)
                    })
                } catch (_: Exception) { contactNotice = "برنامهٔ پیامک پیدا نشد." }
            }
        }
        pendingCommand = null
        matches = emptyList()
    }
    fun handleSpeech(text: String) {
        vm.command(text)
        val command = VoiceContacts.parse(text) ?: return
        pendingCommand = command
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) {
            matches = VoiceContacts.search(context, command.name)
            if (matches.isEmpty()) contactNotice = "مخاطبی با نام «${command.name}» پیدا نشد."
            else if (matches.size == 1) selectContact(matches.first())
        }
    }
    val contactsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val command = pendingCommand
        if (granted && command != null) {
            matches = VoiceContacts.search(context, command.name)
            if (matches.isEmpty()) contactNotice = "مخاطبی با نام «${command.name}» پیدا نشد."
            else if (matches.size == 1) selectContact(matches.first())
        } else contactNotice = "برای پیدا کردن مخاطب، اجازهٔ دسترسی به مخاطبان را فعال کن."
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { vm.files(it) }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { spoken ->
            val command = VoiceContacts.parse(spoken)
            if (command != null && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                vm.command(spoken)
                pendingCommand = command
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            } else handleSpeech(spoken)
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
        })
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (matches.size > 1 && pendingCommand != null) AlertDialog(
            onDismissRequest = { matches = emptyList(); pendingCommand = null },
            title = { Text("کدام مخاطب؟") },
            text = { Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                matches.forEach { contact -> TextButton(onClick = { selectContact(contact) }, modifier = Modifier.fillMaxWidth()) {
                    Text("${contact.name} · ${contact.number}")
                } }
            } },
            confirmButton = { TextButton(onClick = { matches = emptyList(); pendingCommand = null }) { Text("انصراف") } }
        )
        contactNotice?.let { notice -> AlertDialog(onDismissRequest = { contactNotice = null },
            title = { Text("دستیار مخاطبان") }, text = { Text(notice) },
            confirmButton = { TextButton(onClick = { contactNotice = null }) { Text("باشه") } }) }
        Scaffold(containerColor = Bg, bottomBar = { BottomBar(tab) { tab = it } }) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
            0 -> {
            Column(Modifier.padding(horizontal = 18.dp).verticalScroll(rememberScrollState())) {
                Spacer(Modifier.height(18.dp))
                Text("Nima AI", color = Navy, fontWeight = FontWeight.Black, fontSize = 30.sp)
                Text("دستیار هوشمند املاک", color = Color.Gray)
                Spacer(Modifier.height(18.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Navy), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("امروز چه کاری انجام بدهم؟", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("مثلاً بگو: «به علی زنگ بزن» یا «به سارا پیام بده بگو سلام»", color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(s.command, vm::command, modifier = Modifier.fillMaxWidth(), minLines = 3,
                            placeholder = { Text("مثلاً برای این ملک یک پست لوکس و ریلز ۳۰ ثانیه‌ای بساز") },
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.White, unfocusedContainerColor = Color.White))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) }, colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                                Icon(Icons.Rounded.Mic, null); Spacer(Modifier.width(6.dp)); Text("صوتی", color = Navy)
                            }
                            Button(onClick = vm::generate, enabled = !s.busy, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                                Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text("ساخت محتوا", color = Navy)
                            }
                        }
                        OutlinedButton(onClick = { tab = 3 }, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.Rounded.Search, null); Spacer(Modifier.width(8.dp)); Text("تحقیق با سؤال نوشتاری")
                        }
                        Text("فرمان صوتی در کادر نوشته می‌شود؛ برای تولید محتوا دکمهٔ ساخت محتوا را بزنید.",
                            color = Color.White, fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("مشخصات ملک", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                BriefForm(s.brief, vm::brief)
                OutlinedButton(onClick = { files.launch(arrayOf("image/*", "video/*")) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("انتخاب عکس و ویدئو (${s.selectedFiles.size})")
                }
                if (s.drafts.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp)); Text("خروجی‌های آماده", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    s.drafts.forEach { draft -> DraftCard(draft, { vm.approve(draft.id) }) {
                        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, draft.body) }
                        context.startActivity(Intent.createChooser(send, "اشتراک‌گذاری با…"))
                    } }
                }
                Spacer(Modifier.height(24.dp))
            }
            }
            1 -> ToolsScreen()
            2 -> HistoryScreen(s.history) { vm.openProject(it); tab = 0 }
            3 -> ResearchScreen(s.researchQuery, s.researchAnswer, s.researchBusy, vm::researchQuery, vm::research)
            else -> SettingsScreen(s.onlineMode, vm.currentModel(), vm::saveSettings, vm::clearKey)
            }
            s.message?.let { Snackbar(modifier = Modifier.padding(16.dp).align(Alignment.BottomCenter), action = { TextButton(onClick = vm::dismissMessage) { Text("باشه") } }) { Text(it) } }
            }
        }
    }
}

@Composable private fun BriefForm(b: PropertyBrief, update: (PropertyBrief) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NimaField("محله", b.district, { update(b.copy(district = it)) }, Modifier.weight(1f))
            NimaField("متراژ", b.area, { update(b.copy(area = it)) }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            NimaField("تعداد خواب", b.rooms, { update(b.copy(rooms = it)) }, Modifier.weight(1f))
            NimaField("قیمت", b.price, { update(b.copy(price = it)) }, Modifier.weight(1f))
        }
        NimaField("ویژگی‌های مهم", b.highlights, { update(b.copy(highlights = it)) }, Modifier.fillMaxWidth())
    }
}

@Composable private fun NimaField(label: String, value: String, change: (String) -> Unit, modifier: Modifier) =
    OutlinedTextField(value, change, modifier = modifier, label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp))

@Composable private fun DraftCard(d: Draft, approve: () -> Unit, share: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Navy)
                AssistChip(onClick = {}, label = { Text(if (d.approved) "تأیید شده" else "پیش‌نویس") })
            }
            Text(d.body, modifier = Modifier.padding(vertical = 10.dp), lineHeight = 24.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!d.approved) Button(onClick = approve) { Icon(Icons.Rounded.Check, null); Text(" تأیید") }
                OutlinedButton(onClick = share, enabled = d.approved) { Icon(Icons.Rounded.Share, null); Text(" اشتراک") }
            }
        }
    }
}

@Composable private fun ToolsScreen() {
    val context = LocalContext.current
    val tools = listOf(
        Triple("Google Flow", "ساخت تیزر و کلیپ عمودی", "https://labs.google/fx/tools/flow"),
        Triple("Gemini", "ایده‌پردازی و کار با فایل‌ها", "https://gemini.google.com"),
        Triple("Canva", "طراحی پست، استوری و کاور", "https://www.canva.com")
    )
    Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState())) {
        Text("ابزارهای تولید محتوا", color = Navy, fontWeight = FontWeight.Black, fontSize = 26.sp)
        Text("خروجی Nima AI را کپی کن و در ابزار موردنظر ادامه بده.", color = Color.Gray, modifier = Modifier.padding(vertical = 8.dp))
        tools.forEach { (name, description, url) ->
            Card(Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.OpenInNew, null, tint = Gold)
                    Column(Modifier.padding(horizontal = 12.dp).weight(1f)) { Text(name, fontWeight = FontWeight.Bold); Text(description, color = Color.Gray) }
                    Button(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text("باز کردن") }
                }
            }
        }
        Text("Nima AI بدون اجازه شما چیزی منتشر نمی‌کند.", color = Color.Gray, modifier = Modifier.padding(top = 20.dp))
    }
}

@Composable private fun HistoryScreen(items: List<SavedProject>, open: (SavedProject) -> Unit) {
    Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState())) {
        Text("سوابق پروژه‌ها", color = Navy, fontWeight = FontWeight.Black, fontSize = 26.sp)
        if (items.isEmpty()) Text("هنوز پروژه‌ای ساخته نشده است.", color = Color.Gray, modifier = Modifier.padding(top = 16.dp))
        items.forEach { p ->
            Card(onClick = { open(p) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Apartment, null, tint = Gold)
                    Column(Modifier.padding(horizontal = 12.dp).weight(1f)) { Text(p.district, fontWeight = FontWeight.Bold); Text("${p.drafts.size} خروجی", color = Color.Gray) }
                    Icon(Icons.Rounded.ChevronLeft, null)
                }
            }
        }
    }
}

@Composable private fun SettingsScreen(online: Boolean, currentModel: String, save: (String, String) -> Unit, clear: () -> Unit) {
    var key by remember { mutableStateOf("") }
    var model by remember { mutableStateOf(currentModel) }
    Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState())) {
        Text("تنظیمات هوش مصنوعی", color = Navy, fontWeight = FontWeight.Black, fontSize = 26.sp)
        AssistChip(onClick = {}, label = { Text(if (online) "آنلاین" else "آفلاین") }, leadingIcon = { Icon(if (online) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null) })
        Text("کلید Gemini را از Google AI Studio بگیرید و فقط همین‌جا وارد کنید. سهمیهٔ رایگان به پروژهٔ شما بستگی دارد.", color = Color.Gray, modifier = Modifier.padding(vertical = 12.dp))
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Gemini API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("مدل") }, singleLine = true)
        Button(onClick = { save(key, model); key = "" }, Modifier.fillMaxWidth().padding(top = 12.dp)) { Icon(Icons.Rounded.Lock, null); Text(" ذخیره امن روی گوشی") }
        if (online) OutlinedButton(onClick = clear, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("پاک‌کردن کلید و بازگشت به حالت آفلاین") }
        Text("برای نسخه عمومی و انتشار در بازار، کلید نباید داخل اپ کاربر قرار بگیرد و باید از واسط امن استفاده شود.", color = Color.Gray, modifier = Modifier.padding(top = 16.dp))
    }
}

@Composable private fun ResearchScreen(
    query: String, answer: String, busy: Boolean, edit: (String) -> Unit, research: () -> Unit
) {
    val context = LocalContext.current
    Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState())) {
        Text("تحقیق", color = Navy, fontWeight = FontWeight.Black, fontSize = 26.sp)
        Text("سؤال را بنویس و دکمهٔ تحقیق را بزن؛ نیازی به فرمان صوتی نیست.",
            color = Color.Gray, modifier = Modifier.padding(vertical = 12.dp))
        OutlinedTextField(query, edit, Modifier.fillMaxWidth(), label = { Text("دربارهٔ چه موضوعی تحقیق کنم؟") }, minLines = 3)
        Button(onClick = research, enabled = !busy, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Icon(Icons.Rounded.Search, null); Text(if (busy) " در حال تحقیق..." else " تحقیق با Gemini")
        }
        OutlinedButton(
            onClick = {
                val url = "https://www.google.com/search?q=" + Uri.encode(query)
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            },
            enabled = query.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) { Text("جست‌وجوی زنده در وب") }
        Text("پاسخ Gemini جست‌وجوی زنده ندارد. برای خبر، قیمت و قوانین روز از دکمهٔ جست‌وجوی وب استفاده کن.",
            color = Color.Gray, modifier = Modifier.padding(top = 12.dp))
        if (answer.isNotBlank()) {
            Text("نتیجهٔ تحقیق", fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
            Card(Modifier.fillMaxWidth().padding(top = 8.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                Text(answer, Modifier.padding(16.dp), lineHeight = 25.sp)
            }
        }
    }
}

@Composable private fun BottomBar(selected: Int, choose: (Int) -> Unit) {
    NavigationBar(containerColor = Color.White) {
        NavigationBarItem(selected == 0, { choose(0) }, { Icon(Icons.Rounded.Home, null) }, label = { Text("خانه") })
        NavigationBarItem(selected == 1, { choose(1) }, { Icon(Icons.Rounded.AutoAwesome, null) }, label = { Text("ابزارها") })
        NavigationBarItem(selected == 2, { choose(2) }, { Icon(Icons.Rounded.History, null) }, label = { Text("سوابق") })
        NavigationBarItem(selected == 3, { choose(3) }, { Icon(Icons.Rounded.Search, null) }, label = { Text("تحقیق") })
        NavigationBarItem(selected == 4, { choose(4) }, { Icon(Icons.Rounded.Settings, null) }, label = { Text("تنظیمات") })
    }
}
