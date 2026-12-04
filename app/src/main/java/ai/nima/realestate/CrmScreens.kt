package ai.nima.realestate

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Ink = Color(0xFFF4F1EA)
private val Panel = Color(0xFF222723)
private val Accent = Color(0xFFC8AD79)

@Composable fun FilingScreen(vm: MainViewModel) {
    val s = vm.state
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<LandFile?>(null) }
    var showForm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        CrmHeader("فایلینگ زمین", "${s.properties.size} فایل ثبت شده")
        Spacer(Modifier.height(16.dp))
        Button(onClick = { editing = LandFile(); showForm = true }, modifier = Modifier.fillMaxWidth()) { Text("+ ثبت زمین جدید") }
        CrmField("جستجو در عنوان، منطقه، متراژ و توضیحات", query) { query = it }
        val visible = s.properties.filter { query.isBlank() || listOf(it.title, it.district, it.area, it.description).any { field -> field.contains(query, true) } }
        if (visible.isEmpty()) Text("فایلی پیدا نشد.", color = Ink, modifier = Modifier.padding(20.dp))
        visible.forEach { p -> CrmCard {
            Text(p.title, color = Ink, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Text("${p.district}  •  ${p.area} متر  •  ${p.price}", color = Accent)
            Text("کاربری: ${p.use.ifBlank { "ثبت نشده" }} | سند: ${p.deed.ifBlank { "ثبت نشده" }}", color = Ink)
            Text("مالک: ${p.owner}  ${p.phone}", color = Ink)
            Text("وضعیت: ${p.status}", color = Accent)
            if (p.description.isNotBlank()) Text(p.description, color = Ink)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { editing = p; showForm = true }) { Text("ویرایش") }
                TextButton(onClick = { vm.deleteProperty(p.id) }) { Text("حذف") }
            }
        } }
    }
    if (showForm) editing?.let { initial -> PropertyDialog(initial, onSave = { vm.saveProperty(it); showForm = false }, onDismiss = { showForm = false }) }
}

@Composable fun ClientsScreen(vm: MainViewModel) {
    val s = vm.state
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ClientFile?>(null) }
    var showForm by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        CrmHeader("مشتریان", "${s.clients.size} مخاطب ثبت شده")
        Spacer(Modifier.height(16.dp))
        Button(onClick = { editing = ClientFile(); showForm = true }, modifier = Modifier.fillMaxWidth()) { Text("+ ثبت مشتری جدید") }
        CrmField("جستجو در نام، شماره و منطقه", query) { query = it }
        s.clients.filter { query.isBlank() || listOf(it.name, it.phone, it.desiredDistrict).any { field -> field.contains(query, true) } }.forEach { c -> CrmCard {
            Text(c.name, color = Ink, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Text(c.phone, color = Accent)
            Text("منطقهٔ مدنظر: ${c.desiredDistrict} | بودجه: ${c.budget}", color = Ink)
            if (c.notes.isNotBlank()) Text(c.notes, color = Ink)
            Row { TextButton(onClick = { editing = c; showForm = true }) { Text("ویرایش") }; TextButton(onClick = { vm.deleteClient(c.id) }) { Text("حذف") } }
        } }
    }
    if (showForm) editing?.let { initial -> ClientDialog(initial, onSave = { vm.saveClient(it); showForm = false }, onDismiss = { showForm = false }) }
}

@Composable fun FollowUpsScreen(vm: MainViewModel) {
    val s = vm.state
    var note by remember { mutableStateOf("") }
    var selectedClient by remember { mutableStateOf<Long?>(null) }
    var selectedProperty by remember { mutableStateOf<Long?>(null) }
    var due by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    val format = remember { SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(18.dp)) {
        CrmHeader("پیگیری‌ها", "${s.followUps.count { !it.done }} کار باز")
        CrmCard {
            Text("پیگیری جدید", color = Ink, fontWeight = FontWeight.Bold)
            CrmField("موضوع پیگیری", note) { note = it }
            CrmField("تاریخ میلادی، مانند 2026-10-01", due) { due = it }
            Text("مشتری", color = Ink)
            DropdownChoice(s.clients.map { it.id to it.name }, selectedClient) { selectedClient = it }
            Text("زمین", color = Ink)
            DropdownChoice(s.properties.map { it.id to it.title }, selectedProperty) { selectedProperty = it }
            if (error.isNotBlank()) Text(error, color = Color(0xFFFFB4A8))
            Button(onClick = {
                val parsed = runCatching { if (due.isBlank()) Date() else format.parse(due) }.getOrNull()
                if (parsed == null) error = "تاریخ معتبر وارد کن"
                else if (note.isBlank()) error = "موضوع پیگیری لازم است"
                else { vm.saveFollowUp(FollowUp(clientId = selectedClient ?: 0, propertyId = selectedProperty ?: 0, note = note, dueAt = parsed.time)); note = ""; due = ""; error = "" }
            }) { Text("ذخیره پیگیری") }
        }
        s.followUps.sortedWith(compareBy<FollowUp> { it.done }.thenBy { it.dueAt }).forEach { f -> CrmCard {
            Text(f.note, color = Ink, fontWeight = FontWeight.Bold)
            Text("${format.format(Date(f.dueAt))}  •  ${s.clients.firstOrNull { it.id == f.clientId }?.name ?: "بدون مشتری"}  •  ${s.properties.firstOrNull { it.id == f.propertyId }?.title ?: "بدون زمین"}", color = Accent)
            if (!f.done) TextButton(onClick = { vm.markFollowUpDone(f.id) }) { Text("انجام شد") }
            else Text("انجام شده", color = Ink)
        } }
    }
}

@Composable private fun DropdownChoice(items: List<Pair<Long, String>>, current: Long?, set: (Long?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box { OutlinedButton(onClick = { expanded = true }) { Text(items.firstOrNull { it.first == current }?.second ?: "انتخاب اختیاری") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text("بدون انتخاب") }, onClick = { set(null); expanded = false })
            items.forEach { (id, label) -> DropdownMenuItem(text = { Text(label) }, onClick = { set(id); expanded = false }) }
        }
    }
}

@Composable private fun PropertyDialog(initial: LandFile, onSave: (LandFile) -> Unit, onDismiss: () -> Unit) {
    var value by remember(initial.id) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("مشخصات زمین") }, text = {
        Column(Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState())) {
            CrmField("عنوان فایل *", value.title) { value = value.copy(title = it) }
            CrmField("منطقه *", value.district) { value = value.copy(district = it) }
            CrmField("متراژ", value.area) { value = value.copy(area = it) }
            CrmField("قیمت", value.price) { value = value.copy(price = it) }
            CrmField("کاربری", value.use) { value = value.copy(use = it) }
            CrmField("وضعیت سند", value.deed) { value = value.copy(deed = it) }
            CrmField("نام مالک", value.owner) { value = value.copy(owner = it) }
            CrmField("شماره مالک", value.phone) { value = value.copy(phone = it) }
            CrmField("وضعیت فایل", value.status) { value = value.copy(status = it) }
            CrmField("توضیحات", value.description) { value = value.copy(description = it) }
        }
    }, confirmButton = { Button(onClick = { onSave(value) }, enabled = value.title.isNotBlank() && value.district.isNotBlank()) { Text("ذخیره") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } })
}

@Composable private fun ClientDialog(initial: ClientFile, onSave: (ClientFile) -> Unit, onDismiss: () -> Unit) {
    var value by remember(initial.id) { mutableStateOf(initial) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("مشخصات مشتری") }, text = {
        Column(Modifier.heightIn(max = 490.dp).verticalScroll(rememberScrollState())) {
            CrmField("نام *", value.name) { value = value.copy(name = it) }
            CrmField("شماره تماس *", value.phone) { value = value.copy(phone = it) }
            CrmField("منطقهٔ مدنظر", value.desiredDistrict) { value = value.copy(desiredDistrict = it) }
            CrmField("بودجه", value.budget) { value = value.copy(budget = it) }
            CrmField("یادداشت", value.notes) { value = value.copy(notes = it) }
        }
    }, confirmButton = { Button(onClick = { onSave(value) }, enabled = value.name.isNotBlank() && value.phone.isNotBlank()) { Text("ذخیره") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } })
}

@Composable private fun CrmField(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(value = value, onValueChange = change, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), label = { Text(label) }, singleLine = true)
}
@Composable private fun CrmHeader(title: String, subtitle: String) {
    Text(title, color = Ink, fontSize = 28.sp, fontWeight = FontWeight.Black)
    Text(subtitle, color = Accent)
}
@Composable private fun CrmCard(content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth().padding(vertical = 7.dp), shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)
    }
}
