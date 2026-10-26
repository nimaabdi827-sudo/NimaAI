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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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

private val Navy = Color(0xFF202A38)
private val Gold = Color(0xFFF1C784)
private val Bg = Color(0xFF0C1118)
private val Panel = Color(0xFF171E28)
private val Muted = Color(0xFFAFBACB)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = Gold, onPrimary = Bg, secondary = Gold, background = Bg, surface = Panel, onSurface = Color.White, onSurfaceVariant = Muted)) { NimaApp() } }
    }
}

@Composable fun NimaApp(vm: MainViewModel = viewModel()) {
    val s = vm.state
    val context = LocalContext.current
    val keyboard = LocalSoftwareKeyboardController.current
    var tab by remember { mutableIntStateOf(0) }
    var pendingCommand by remember { mutableStateOf<ContactCommand?>(null) }
    var matches by remember { mutableStateOf<List<PhoneContact>>(emptyList()) }
    var contactNotice by remember { mutableStateOf<String?>(null) }
    fun selectContact(contact: PhoneContact) {
        when (val command = pendingCommand) {
            null -> Unit
            else -> when (command.action) {
                ContactCommand.Action.FIND -> contactNotice = "${contact.name}: ${contact.number}"
                ContactCommand.Action.CALL -> try {
                    context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(contact.number)}")))
                } catch (_: Exception) { contactNotice = "برنامهٔ تماس در دسترس نیست." }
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
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { runCatching { context.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        vm.files(uris)
    }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { spoken ->
            val command = VoiceContacts.parse(spoken)
            if (command != null && ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                vm.command(spoken)
                pendingCommand = command
                contactsPermission.launch(Manifest.permission.READ_CONTACTS)
            } else { handleSpeech(spoken); if (command == null) vm.generate() }
        }
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            try { speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fa-IR")
            }) } catch (_: Exception) { contactNotice = "تشخیص گفتار روی این گوشی در دسترس نیست؛ می‌توانی تایپ کنی." }
        } else contactNotice = "اجازهٔ میکروفن داده نشد؛ فرمان متنی همچنان در دسترس است."
    }
    fun runCommand() {
        if (s.command.isBlank() || s.busy) return
        keyboard?.hide()
        val command = VoiceContacts.parse(s.command)
        if (command == null) vm.generate()
        else if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED) handleSpeech(s.command)
        else { pendingCommand = command; contactsPermission.launch(Manifest.permission.READ_CONTACTS) }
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
            Column(Modifier.padding(horizontal = 18.dp).verticalScroll(rememberScrollState()).testTag("workspace-scroll")) {
                Spacer(Modifier.height(18.dp))
                Text("NIMA AI", color = Color.White, fontWeight = FontWeight.Black, fontSize = 28.sp, letterSpacing = 4.sp)
                Text("Nima’s personal AI · 0.6.0 preview", color = Muted)
                Spacer(Modifier.height(16.dp))
                AvatarHero(s.busy, s.onlineMode)
                Spacer(Modifier.height(18.dp))
                Card(colors = CardDefaults.cardColors(containerColor = Navy), shape = RoundedCornerShape(24.dp)) {
                    Column(Modifier.padding(18.dp)) {
                        Text("سلام نیما، امروز چه کاری بسازیم؟", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text("فارسی بنویس یا صحبت کن؛ محتوا بساز یا مخاطبی را پیدا کن.", color = Color.White, fontSize = 12.sp)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(s.command, vm::command, modifier = Modifier.fillMaxWidth().testTag("command-input"), minLines = 2, maxLines = 5,
                            placeholder = { Text("مثلاً برای این ملک یک پست لوکس و ریلز ۳۰ ثانیه‌ای بساز") },
                            colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Panel, unfocusedContainerColor = Panel))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { micPermission.launch(Manifest.permission.RECORD_AUDIO) }, enabled = !s.busy, modifier = Modifier.heightIn(min = 48.dp).testTag("voice-command"), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                                Icon(Icons.Rounded.Mic, null); Spacer(Modifier.width(6.dp)); Text("Speak", color = Bg)
                            }
                            Button(onClick = { runCommand() }, enabled = !s.busy && s.command.isNotBlank(), modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("run-command"), colors = ButtonDefaults.buttonColors(containerColor = Gold)) {
                                Icon(Icons.Rounded.AutoAwesome, null); Spacer(Modifier.width(6.dp)); Text(if (s.busy) "Working…" else "Run command", color = Bg)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Text("Property brief", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                BriefForm(s.brief, vm::brief)
                OutlinedButton(onClick = { files.launch(arrayOf("image/*", "video/*")) }, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.AddPhotoAlternate, null); Spacer(Modifier.width(8.dp)); Text("انتخاب عکس و ویدئو (${s.selectedFiles.size})")
                }
                if (s.drafts.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp)); Text("Your drafts", fontWeight = FontWeight.Bold, fontSize = 19.sp)
                    s.drafts.forEach { draft -> DraftCard(draft, { vm.approve(draft.id) }) {
                        try {
                            val send = if (s.selectedFiles.isEmpty()) Intent(Intent.ACTION_SEND).setType("text/plain")
                                else Intent(Intent.ACTION_SEND_MULTIPLE).setType("*/*").apply {
                                    putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(s.selectedFiles))
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    clipData = android.content.ClipData.newUri(context.contentResolver, "Selected media", s.selectedFiles.first()).apply {
                                        s.selectedFiles.drop(1).forEach { addItem(android.content.ClipData.Item(it)) }
                                    }
                                }
                            send.putExtra(Intent.EXTRA_TEXT, draft.body)
                            context.startActivity(Intent.createChooser(send, "اشتراک‌گذاری با…"))
                        } catch (_: Exception) { contactNotice = "فایل‌ها را دوباره انتخاب کن و تلاش کن." }
                    } }
                }
                Spacer(Modifier.height(20.dp))
                Text("0.6.0 preview · Portrait interface", color = Muted, fontSize = 11.sp)
                Spacer(Modifier.height(24.dp))
            }
            }
            1 -> ToolsScreen()
            2 -> HistoryScreen(s.history) { vm.openProject(it); tab = 0 }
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
    OutlinedTextField(value, change, modifier = modifier.testTag("brief-$label"), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(14.dp))

@Composable private fun DraftCard(d: Draft, approve: () -> Unit, share: () -> Unit) {
    Card(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("draft-${d.type.name}"), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(d.title, Modifier.weight(1f), fontWeight = FontWeight.Bold, color = Gold)
                AssistChip(onClick = {}, label = { Text(if (d.approved) "تأیید شده" else "پیش‌نویس") })
            }
            Text(d.body, modifier = Modifier.padding(vertical = 10.dp), lineHeight = 24.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!d.approved) Button(onClick = approve, modifier = Modifier.heightIn(min = 48.dp).testTag("approve-${d.type.name}")) { Icon(Icons.Rounded.Check, null); Text(" تأیید") }
                OutlinedButton(onClick = share, enabled = d.approved, modifier = Modifier.heightIn(min = 48.dp).testTag("share-${d.type.name}")) { Icon(Icons.Rounded.Share, null); Text(" اشتراک") }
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
        Text("Creative tools", color = Gold, fontWeight = FontWeight.Black, fontSize = 26.sp)
        Text("این میان‌برها ابزار خارجی را باز می‌کنند؛ تولید مستقیم عکس و ویدئو هنوز در اپ اضافه نشده است.", color = Muted, modifier = Modifier.padding(vertical = 8.dp))
        tools.forEach { (name, description, url) ->
            Card(Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.OpenInNew, null, tint = Gold)
                    Column(Modifier.padding(horizontal = 12.dp).weight(1f)) { Text(name, fontWeight = FontWeight.Bold); Text(description, color = Muted) }
                    Button(onClick = { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }) { Text("باز کردن") }
                }
            }
        }
        Text("Nima AI بدون اجازه شما چیزی منتشر نمی‌کند.", color = Muted, modifier = Modifier.padding(top = 20.dp))
    }
}

@Composable private fun HistoryScreen(items: List<SavedProject>, open: (SavedProject) -> Unit) {
    Column(Modifier.padding(18.dp).verticalScroll(rememberScrollState())) {
        Text("Recent projects", color = Gold, fontWeight = FontWeight.Black, fontSize = 26.sp)
        if (items.isEmpty()) Text("هنوز پروژه‌ای ساخته نشده است.", color = Muted, modifier = Modifier.padding(top = 16.dp))
        items.forEach { p ->
            Card(onClick = { open(p) }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Apartment, null, tint = Gold)
                    Column(Modifier.padding(horizontal = 12.dp).weight(1f)) { Text(p.district, fontWeight = FontWeight.Bold); Text("${p.drafts.size} خروجی", color = Muted) }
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
        Text("Connection", color = Gold, fontWeight = FontWeight.Black, fontSize = 26.sp)
        AssistChip(onClick = {}, label = { Text(if (online) "Gemini key configured" else "Local templates") }, leadingIcon = { Icon(if (online) Icons.Rounded.CloudDone else Icons.Rounded.CloudOff, null) })
        Text("کلید Gemini را از Google AI Studio بگیرید و فقط همین‌جا وارد کنید. سهمیهٔ رایگان به پروژهٔ شما بستگی دارد.", color = Muted, modifier = Modifier.padding(vertical = 12.dp))
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("Gemini API Key") }, singleLine = true, visualTransformation = PasswordVisualTransformation())
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("مدل") }, singleLine = true)
        Button(onClick = { save(key, model); key = "" }, Modifier.fillMaxWidth().padding(top = 12.dp)) { Icon(Icons.Rounded.Lock, null); Text(" ذخیره امن روی گوشی") }
        if (online) OutlinedButton(onClick = clear, Modifier.fillMaxWidth().padding(top = 8.dp)) { Text("پاک‌کردن کلید و بازگشت به حالت آفلاین") }
        Text("برای نسخه عمومی و انتشار در بازار، کلید نباید داخل اپ کاربر قرار بگیرد و باید از واسط امن استفاده شود.", color = Muted, modifier = Modifier.padding(top = 16.dp))
    }
}

@Composable private fun BottomBar(selected: Int, choose: (Int) -> Unit) {
    NavigationBar(containerColor = Bg) {
        NavigationBarItem(selected == 0, { choose(0) }, { Icon(Icons.Rounded.Home, null) }, label = { Text("Workspace", fontSize = 10.sp) })
        NavigationBarItem(selected == 1, { choose(1) }, { Icon(Icons.Rounded.AutoAwesome, null) }, label = { Text("Tools", fontSize = 10.sp) })
        NavigationBarItem(selected == 2, { choose(2) }, { Icon(Icons.Rounded.History, null) }, label = { Text("History", fontSize = 10.sp) })
        NavigationBarItem(selected == 3, { choose(3) }, { Icon(Icons.Rounded.Settings, null) }, label = { Text("Settings", fontSize = 10.sp) })
    }
}

@Composable private fun AvatarHero(busy: Boolean, configured: Boolean) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Panel)) {
        Image(painterResource(R.drawable.nima_avatar), "NIMA humanoid portrait",
            modifier = Modifier.fillMaxWidth().aspectRatio(1122f / 1402f).testTag("nima-avatar"), contentScale = ContentScale.Fit)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .30f), Color.Transparent, Color.Transparent, Bg.copy(alpha = .96f)))))
        Text(if (busy) "WORKING ON YOUR REQUEST" else if (configured) "GEMINI KEY CONFIGURED" else "LOCAL CONTENT MODE",
            color = Gold, fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.TopStart).padding(18.dp))
        Column(Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            Text("A familiar face.\nA space for your ideas.", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 29.sp)
            Text("YOUR PERSONAL WORKSPACE", color = Gold, fontSize = 9.sp, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}
