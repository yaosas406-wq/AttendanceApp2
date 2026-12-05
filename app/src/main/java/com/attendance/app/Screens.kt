package com.attendance.app

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.core.content.FileProvider
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

fun openWhatsApp(act: Activity, phone: String, text: String) {
    val digits = phone.filter { it.isDigit() }
    if (digits.isEmpty()) { Toast.makeText(act, "أدخل رقم المدير العام من الإعدادات", Toast.LENGTH_LONG).show(); return }
    act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=${Uri.encode(text)}")))
}

// ================= شاشة الترحيب والرسالة التحفيزية =================
@Composable
fun WelcomeScreen(onStart: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { show = true }
    val date = remember { SimpleDateFormat("EEEE d MMMM yyyy", Locale("ar")).format(Date()) }
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.White, Brand.Bg))).padding(24.dp)) {
        AnimatedVisibility(show, modifier = Modifier.align(Alignment.Center),
            enter = fadeIn(tween(800)) + slideInVertically(tween(800)) { it / 6 }) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.logo), null, Modifier.size(200.dp), contentScale = ContentScale.Fit)
                Text(Brand.NAME, color = Brand.Darker, fontWeight = FontWeight.Bold, fontSize = 22.sp, textAlign = TextAlign.Center)
                Gap(8)
                Box(Modifier.width(64.dp).height(3.dp).background(Brand.Red, RoundedCornerShape(2.dp)))
                Gap(22)
                Text("السلام عليكم، ${Logic.greeting()}", color = Brand.Dark, fontSize = 18.sp)
                Gap(12)
                Column(Modifier.fillMaxWidth()
                    .background(Brand.Red.copy(alpha = 0.06f), RoundedCornerShape(22.dp))
                    .border(1.dp, Brand.Red.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                    .padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("❝", color = Brand.Red, fontSize = 32.sp)
                    Text(Logic.motivation("IN", 0), color = Brand.Darker, fontSize = 20.sp, fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center, lineHeight = 32.sp)
                }
                Gap(28)
                RedButton("ابدأ تسجيل الحضور", Modifier.fillMaxWidth(), onStart)
                Gap(12)
                Text(date, color = Brand.Muted, fontSize = 13.sp)
            }
        }
    }
}

// ================= نافذة الرقم السري =================
@Composable
fun PinDialog(title: String, subtitle: String, onSubmit: (String) -> Boolean, onCancel: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onCancel, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
        icon = { Icon(Icons.Filled.Lock, null, tint = Brand.Red) },
        title = { Text(title, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(subtitle, color = Brand.Muted, fontSize = 13.sp)
                Gap(10)
                OutlinedTextField(pin, { pin = it; err = false }, singleLine = true, isError = err,
                    shape = RoundedCornerShape(12.dp),
                    label = { Text(if (err) "الرقم غير صحيح" else "الرقم السري") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
            }
        },
        confirmButton = { TextButton({ if (!onSubmit(pin)) err = true }) { Text("تأكيد", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onCancel) { Text("إلغاء") } })
}

// ================= نتيجة التسجيل =================
@Composable
fun ResultDialog(r: PunchResult, onClose: () -> Unit) {
    LaunchedEffect(r) { delay(10_000); onClose() }
    val late = r.note.startsWith("متأخر")
    val (icon, col, title) = when (r.kind) {
        "IN" -> Triple(Icons.Filled.CheckCircle, if (late) Brand.Warn else Brand.Ok, "تم تسجيل حضورك")
        "OUT" -> Triple(Icons.Filled.CheckCircle, Brand.Ok, "تم تسجيل خروجك")
        "DONE" -> Triple(Icons.Filled.Info, Brand.Dark, "مسجَّل مسبقاً")
        else -> Triple(Icons.Filled.Warning, Brand.Bad, "لم يكتمل التسجيل")
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(26.dp), color = Color.White) {
            Column(Modifier.padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, tint = col, modifier = Modifier.size(68.dp))
                Gap(6)
                Text(title, color = col, fontWeight = FontWeight.Bold, fontSize = 21.sp)
                if (r.name.isNotBlank()) Text(r.name, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                if (r.time.isNotBlank()) {
                    Gap(6)
                    Text(r.time, color = Brand.Darker, fontWeight = FontWeight.Bold, fontSize = 44.sp)
                    Text(r.place, color = Brand.Muted)
                }
                if (r.note.isNotBlank()) { Gap(8); Pill(r.note, col) }
                if (r.msg.isNotBlank()) { Gap(8); Text(r.msg, textAlign = TextAlign.Center) }
                if (r.kind == "IN" || r.kind == "OUT") {
                    Gap(14)
                    Box(Modifier.fillMaxWidth().background(Brand.Red.copy(alpha = 0.07f), RoundedCornerShape(16.dp)).padding(14.dp)) {
                        Text("❝ ${Logic.motivation(r.kind, r.name.length)} ❞", textAlign = TextAlign.Center,
                            color = Brand.Darker, fontWeight = FontWeight.Medium, modifier = Modifier.fillMaxWidth())
                    }
                    Gap(8)
                    Text(if (r.smsSent) "✓ أُرسلت رسالة SMS" else "⚠ تعذّر إرسال SMS", fontSize = 12.sp, color = Brand.Muted)
                }
                Gap(14)
                RedButton("حسناً", Modifier.fillMaxWidth(), onClose)
            }
        }
    }
}

// ================= خروج موظف بواسطة المدير =================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManagerExitDialog(mgrName: String, candidates: List<Employee>, onClose: () -> Unit, onConfirm: (Employee, String) -> Unit) {
    var sel by remember { mutableStateOf<Employee?>(null) }
    var reason by remember { mutableStateOf("") }
    val quick = listOf("مهمة عمل", "ظرف طارئ", "إذن مرضي", "إذن من الإدارة")
    val chip = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand.Red.copy(alpha = 0.15f))
    AlertDialog(
        onDismissRequest = onClose, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
        title = { Text("تسجيل خروج موظف", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("بواسطة: $mgrName", color = Brand.Muted, fontSize = 12.sp)
                if (candidates.isEmpty()) {
                    Text("لا يوجد موظفون حاضرون لم يسجلوا خروجهم.")
                } else {
                    Text("اختر الموظف", fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        candidates.forEach { c -> FilterChip(selected = sel?.id == c.id, onClick = { sel = c }, label = { Text(c.name) }, colors = chip) }
                    }
                    Text("سبب الخروج", fontWeight = FontWeight.Medium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        quick.forEach { q -> FilterChip(selected = reason == q, onClick = { reason = q }, label = { Text(q) }, colors = chip) }
                    }
                    F("اكتب السبب", reason) { reason = it }
                }
            }
        },
        confirmButton = {
            TextButton({ val s = sel; if (s != null && reason.isNotBlank()) onConfirm(s, reason.trim()) }) {
                Text("تسجيل الخروج", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClose) { Text("إلغاء") } })
}

@Composable
fun ExcuseDialog(name: String, onClose: () -> Unit, onSave: (String) -> Unit) {
    var t by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
        title = { Text("عذر غياب - $name", fontWeight = FontWeight.Bold) },
        text = { F("نص العذر", t) { t = it } },
        confirmButton = { TextButton({ if (t.isNotBlank()) onSave(t.trim()) }) { Text("حفظ", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClose) { Text("إلغاء") } })
}

// ================= تسجيل الحضور/الخروج =================
@Composable
fun PunchScreen(act: FragmentActivity, dao: AttDao, prefs: Prefs) {
    val emps by dao.employees().collectAsState(emptyList())
    val now by rememberNow()
    val day = Logic.day(now)
    val ps by remember(day) { dao.punchesOfDay(day) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var sel by remember { mutableStateOf<Employee?>(null) }
    var result by remember { mutableStateOf<PunchResult?>(null) }
    var mgrPin by remember { mutableStateOf(false) }
    var mgr by remember { mutableStateOf<Pair<String, Int?>?>(null) }
    val places = prefs.placeNames

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text("${Logic.greeting()}، اختر اسمك", fontWeight = FontWeight.Bold, fontSize = 20.sp)
            Text("ثم أدخل رقمك السري وأكّد بصمتك", color = Brand.Muted, fontSize = 13.sp)
        }
        item {
            OutlinedButton({ mgrPin = true }, Modifier.fillMaxWidth().height(48.dp), shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Brand.Red), colors = ButtonDefaults.outlinedButtonColors(contentColor = Brand.Red)) {
                Icon(Icons.Filled.ExitToApp, null)
                Spacer(Modifier.width(8.dp))
                Text("خروج موظف (مدير المخزن)", fontWeight = FontWeight.Bold)
            }
        }
        if (emps.isEmpty()) item {
            Panel { Text("لا يوجد موظفون بعد. أضفهم من تبويب الموظفون (رقم الإدارة الافتراضي 1234).") }
        }
        places.forEachIndexed { idx, pname ->
            val list = emps.filter { it.place == idx }
            if (list.isNotEmpty()) {
                item(key = "h$idx") { Gap(6); SectionTitle(pname, PlaceColors[idx], "${list.size} موظف") }
                items(list, key = { it.id }) { e ->
                    val mine = ps.filter { it.employeeId == e.id }
                    val inn = mine.firstOrNull { it.type == "IN" }
                    val out = mine.firstOrNull { it.type == "OUT" }
                    val (label, color) = when {
                        out != null -> "اكتمل اليوم" to Brand.Ok
                        inn != null -> "تسجيل خروج" to Brand.Warn
                        else -> "تسجيل حضور" to Brand.Red
                    }
                    Card(onClick = { sel = e }, enabled = out == null, shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White, disabledContainerColor = Color.White),
                        elevation = CardDefaults.cardElevation(2.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(e.name, PlaceColors[idx])
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text("دوام ${Logic.hhmm(e.startMin)} - ${Logic.hhmm(e.endMin)}" +
                                    (inn?.let { "  •  حضر ${Logic.hm(it.time)}" } ?: ""), color = Brand.Muted, fontSize = 12.sp)
                            }
                            Pill(label, color)
                        }
                    }
                }
            }
        }
    }
    sel?.let { e ->
        PinDialog("الرقم السري", e.name, {
            if (it == e.pin) { sel = null; scope.launch { result = runPunch(act, dao, prefs, e) }; true } else false
        }, { sel = null })
    }
    if (mgrPin) PinDialog("رقم المدير", "خروج موظف بسبب", { pin ->
        val m = emps.firstOrNull { it.isManager && it.pin == pin }
        when {
            m != null -> { mgr = m.name to m.place; mgrPin = false; true }
            pin == prefs.adminPin -> { mgr = "الإدارة" to null; mgrPin = false; true }
            else -> false
        }
    }, { mgrPin = false })
    mgr?.let { (mname, mplace) ->
        val cands = emps.filter { e ->
            (mplace == null || e.place == mplace) &&
                ps.any { it.employeeId == e.id && it.type == "IN" } && ps.none { it.employeeId == e.id && it.type == "OUT" }
        }
        ManagerExitDialog(mname, cands, { mgr = null }) { e, reason ->
            mgr = null
            scope.launch { result = Daily.managerExit(act, dao, prefs, e, mname, reason) }
        }
    }
    result?.let { ResultDialog(it) { result = null } }
}

// ================= لوحة اليوم =================
@Composable
fun TodayScreen(dao: AttDao, prefs: Prefs) {
    val now by rememberNow()
    val day = Logic.day(now)
    val emps by dao.employees().collectAsState(emptyList())
    val ps by remember(day) { dao.punchesOfDay(day) }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var photo by remember { mutableStateOf<String?>(null) }
    var excuseFor by remember { mutableStateOf<Employee?>(null) }
    val ins = ps.filter { it.type == "IN" }
    val absent = emps.count { e -> ins.none { it.employeeId == e.id } && ps.any { it.employeeId == e.id && it.type == "ABSENT" } }
    val places = prefs.placeNames

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Text(day, color = Brand.Muted, fontSize = 13.sp)
            Gap(8)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("حاضر", ins.size, Brand.Ok, Modifier.weight(1f))
                StatCard("متأخر", ins.count { it.lateMin > 0 }, Brand.Warn, Modifier.weight(1f))
                StatCard("غائب", absent, Brand.Bad, Modifier.weight(1f))
            }
        }
        places.forEachIndexed { idx, pname ->
            val list = emps.filter { it.place == idx }
            if (list.isNotEmpty()) {
                item(key = "h$idx") {
                    Gap(6)
                    SectionTitle(pname, PlaceColors[idx], "${list.count { e -> ins.any { it.employeeId == e.id } }} / ${list.size} حاضر")
                }
                items(list, key = { it.id }) { e ->
                    val mine = ps.filter { it.employeeId == e.id }
                    val i = mine.firstOrNull { it.type == "IN" }; val o = mine.firstOrNull { it.type == "OUT" }
                    val ab = mine.firstOrNull { it.type == "ABSENT" }
                    val (text, color) = when {
                        i != null -> ("حضر ${Logic.hm(i.time)}" + (if (i.lateMin > 0) " • تأخير ${i.lateMin} د" else "") +
                            (o?.let {
                                " • خرج ${Logic.hm(it.time)}" + (it.byManager?.let { m -> " بإذن $m" } ?: "") +
                                    (it.reason?.let { r -> " ($r)" } ?: "") + if (it.earlyMin > 0) " (مبكر ${it.earlyMin} د)" else ""
                            } ?: "")) to (if (i.lateMin > 0) Brand.Warn else Brand.Ok)
                        ab != null -> ("غائب" + (ab.reason?.let { " • العذر: $it" } ?: "")) to Brand.Bad
                        else -> "لم يسجل بعد" to Brand.Muted
                    }
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Avatar(e.name, PlaceColors[idx])
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            if (i == null) TextButton({ excuseFor = e }) { Text("عذر") }
                            else (i.selfie ?: o?.selfie)?.let { path -> TextButton({ photo = path }) { Text("الصورة") } }
                        }
                    }
                }
            }
        }
    }
    excuseFor?.let { e -> ExcuseDialog(e.name, { excuseFor = null }) { t -> scope.launch { Daily.setExcuse(dao, e, t) }; excuseFor = null } }
    photo?.let { p ->
        val bmp = remember(p) { Selfie.load(p) }
        AlertDialog(onDismissRequest = { photo = null }, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
            confirmButton = { TextButton({ photo = null }) { Text("إغلاق") } },
            text = { if (bmp != null) Image(bmp.asImageBitmap(), null) else Text("تعذّر فتح الصورة") })
    }
}

// ================= الموظفون =================
@Composable
fun EmployeesScreen(act: Activity, dao: AttDao, prefs: Prefs) {
    val emps by dao.employees().collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    var adding by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Employee?>(null) }
    var del by remember { mutableStateOf<Employee?>(null) }
    var enroll by remember { mutableStateOf<Employee?>(null) }
    val places = prefs.placeNames
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 100.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("${emps.size} موظف", color = Brand.Muted, fontSize = 13.sp) }
            items(emps, key = { it.id }) { e ->
                val pc = PlaceColors[e.place.coerceIn(0, 2)]
                Panel {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Avatar(e.name, pc)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(e.name, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            Text("${e.phone}  •  ${Logic.hhmm(e.startMin)} - ${Logic.hhmm(e.endMin)}", color = Brand.Muted, fontSize = 12.sp)
                            Gap(4)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Pill(places[e.place.coerceIn(0, 2)], pc)
                                if (e.isManager) Pill("مدير", Brand.Red)
                            }
                        }
                        IconButton({ enroll = e }) { Icon(Icons.Filled.Fingerprint, "بصمة", tint = Brand.Dark) }
                        IconButton({ edit = e }) { Icon(Icons.Filled.Edit, "تعديل", tint = Brand.Dark) }
                        IconButton({ del = e }) { Icon(Icons.Filled.Delete, "إيقاف", tint = Brand.Bad) }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(onClick = { adding = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            containerColor = Brand.Red, contentColor = Color.White,
            icon = { Icon(Icons.Filled.Add, null) }, text = { Text("إضافة موظف", fontWeight = FontWeight.Bold) })
    }
    if (adding || edit != null) EmpDialog(edit, places, { adding = false; edit = null }) { e ->
        scope.launch { dao.saveEmployee(e) }; adding = false; edit = null
    }
    del?.let { e ->
        AlertDialog(onDismissRequest = { del = null }, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
            title = { Text("إيقاف الموظف؟") }, text = { Text("سيختفي ${e.name} من القوائم، وتبقى سجلاته في التقارير.") },
            confirmButton = { TextButton({ scope.launch { dao.deactivate(e.id) }; del = null }) { Text("إيقاف", color = Brand.Bad) } },
            dismissButton = { TextButton({ del = null }) { Text("إلغاء") } })
    }
    enroll?.let { e ->
        AlertDialog(onDismissRequest = { enroll = null }, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
            icon = { Icon(Icons.Filled.Fingerprint, null, tint = Brand.Red) },
            title = { Text("إدخال بصمة ${e.name}", fontWeight = FontWeight.Bold) },
            text = { Text("سيفتح التطبيق إعدادات البصمة في الجوال. سلّم الجوال للموظف ليضع إصبعه ويكمل التسجيل.\n\nملاحظة: البصمات تُحفظ داخل نظام الجوال لا داخل التطبيق، والجوال يقبل عادة حتى 5 بصمات، وهويّة الموظف الفعلية رقمه السري.") },
            confirmButton = { TextButton({ enroll = null; openFingerprintEnroll(act) }) { Text("فتح إعدادات البصمة", fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton({ enroll = null }) { Text("إلغاء") } })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmpDialog(e: Employee?, places: List<String>, onClose: () -> Unit, onSave: (Employee) -> Unit) {
    var name by remember { mutableStateOf(e?.name ?: "") }
    var phone by remember { mutableStateOf(e?.phone ?: "") }
    var pin by remember { mutableStateOf(e?.pin ?: "") }
    var start by remember { mutableStateOf(Logic.hhmm(e?.startMin ?: 480)) }
    var end by remember { mutableStateOf(Logic.hhmm(e?.endMin ?: 960)) }
    var grace by remember { mutableStateOf((e?.graceMin ?: 10).toString()) }
    var place by remember { mutableStateOf(e?.place ?: 0) }
    var manager by remember { mutableStateOf(e?.isManager ?: false) }
    AlertDialog(
        onDismissRequest = onClose, shape = RoundedCornerShape(22.dp), containerColor = Color.White,
        title = { Text(if (e == null) "موظف جديد" else "تعديل موظف", fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                F("الاسم", name) { name = it }
                F("رقم الجوال مع رمز الدولة (+967...)", phone) { phone = it }
                F("الرقم السري (4 أرقام أو أكثر)", pin) { pin = it }
                Text("مكان العمل", fontWeight = FontWeight.Medium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    places.forEachIndexed { i, n ->
                        FilterChip(selected = place == i, onClick = { place = i }, label = { Text(n) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand.Red.copy(alpha = 0.15f)))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("مدير هذا المكان (يسجل خروج موظفيه)", Modifier.weight(1f)); Switch(manager, { manager = it })
                }
                F("بداية الدوام HH:mm", start) { start = it }
                F("نهاية الدوام HH:mm", end) { end = it }
                F("مهلة السماح (دقائق)", grace) { grace = it }
            }
        },
        confirmButton = {
            TextButton({
                val s = Logic.parseHm(start); val en = Logic.parseHm(end)
                if (name.isNotBlank() && phone.isNotBlank() && pin.length >= 4 && s != null && en != null)
                    onSave(Employee(id = e?.id ?: 0, name = name.trim(), phone = phone.trim(), pin = pin,
                        startMin = s, endMin = en, graceMin = grace.toIntOrNull() ?: 0, place = place, isManager = manager))
            }) { Text("حفظ", fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClose) { Text("إلغاء") } })
}

// ================= التقارير =================
@Composable
fun ReportScreen(act: Activity, dao: AttDao, prefs: Prefs) {
    var month by remember { mutableStateOf(SimpleDateFormat("yyyy-MM", Locale.US).format(Date())) }
    var rows by remember { mutableStateOf(emptyList<MonthRow>()) }
    LaunchedEffect(month) { rows = Logic.summary(dao, month) }
    val scope = rememberCoroutineScope()
    val places = prefs.placeNames
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Panel {
                SectionTitle("تقرير المدير العام", Brand.Red)
                Gap(6)
                Text("يُرسل تقرير نهائي تلقائياً بعد منتصف الليل عبر SMS إلى رقم المدير العام. ويمكنك إرسال تقرير اليوم الآن عبر واتساب بضغطة واحدة.",
                    color = Brand.Muted, fontSize = 12.sp)
                Gap(10)
                RedButton("إرسال تقرير اليوم عبر واتساب", Modifier.fillMaxWidth()) {
                    scope.launch { openWhatsApp(act, prefs.gmPhone, Daily.dailyReport(dao, prefs, Logic.day(System.currentTimeMillis()), false)) }
                }
                Gap(8)
                OutlineRed("إرسال تقرير اليوم SMS (تجربة)", Modifier.fillMaxWidth()) {
                    scope.launch {
                        if (prefs.gmPhone.isBlank()) Toast.makeText(act, "أدخل رقم المدير العام من الإعدادات", Toast.LENGTH_LONG).show()
                        else {
                            val ok = Sms.send(act, prefs.gmPhone, Daily.dailyReport(dao, prefs, Logic.day(System.currentTimeMillis()), false))
                            Toast.makeText(act, if (ok) "تم الإرسال" else "تعذّر الإرسال", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
        item {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ month = Logic.shiftMonth(month, -1) }) { Icon(Icons.Filled.KeyboardArrowRight, "السابق") }
                    Text(month, Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    IconButton({ month = Logic.shiftMonth(month, 1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "التالي") }
                }
                Gap(10)
                RedButton("تصدير الشهر ومشاركته (Excel)", Modifier.fillMaxWidth()) {
                    scope.launch {
                        val f = File(act.cacheDir, "attendance-$month.csv").apply { writeText(Logic.csv(dao, month, places)) }
                        val uri = FileProvider.getUriForFile(act, "${act.packageName}.files", f)
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/csv"; putExtra(Intent.EXTRA_STREAM, uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        act.startActivity(Intent.createChooser(send, "مشاركة التقرير"))
                    }
                }
            }
        }
        if (rows.isEmpty()) item { Text("لا توجد حركات في هذا الشهر.", color = Brand.Muted) }
        items(rows) { r ->
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(r.name, PlaceColors[r.place.coerceIn(0, 2)], 40.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.name, fontWeight = FontWeight.Bold)
                        Text(places[r.place.coerceIn(0, 2)], color = Brand.Muted, fontSize = 12.sp)
                    }
                }
                Gap(8)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill("حضور ${r.present}", Brand.Ok)
                    Pill("تأخير ${r.late} (${r.lateMin} د)", Brand.Warn)
                    Pill("غياب ${r.absent}", Brand.Bad)
                }
            }
        }
    }
}

// ================= الإعدادات =================
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(p: Prefs) {
    var absent by remember { mutableStateOf(Logic.hhmm(p.absentAt)) }
    var weekend by remember { mutableStateOf(p.weekend) }
    var selfie by remember { mutableStateOf(p.selfie) }
    var bio by remember { mutableStateOf(p.biometric) }
    var pin by remember { mutableStateOf(p.adminPin) }
    var inT by remember { mutableStateOf(p.inTemplate) }
    var outT by remember { mutableStateOf(p.outTemplate) }
    var names by remember { mutableStateOf(p.placeNames) }
    var gm by remember { mutableStateOf(p.gmPhone) }
    var rep by remember { mutableStateOf(Logic.hhmm(p.reportAt)) }
    val days = listOf(1 to "الأحد", 2 to "الإثنين", 3 to "الثلاثاء", 4 to "الأربعاء", 5 to "الخميس", 6 to "الجمعة", 7 to "السبت")
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Panel {
            SectionTitle("المدير العام والتقرير اليومي", Brand.Red); Gap(8)
            F("رقم المدير العام مع رمز الدولة (+967...)", gm) { gm = it; p.gmPhone = it }
            Gap(6)
            F("وقت إرسال التقرير بعد منتصف الليل HH:mm", rep) { rep = it; Logic.parseHm(it)?.let { m -> p.reportAt = m } }
            Gap(6)
            Text("يصل التقرير النهائي للمدير العام تلقائياً عبر SMS، وللإرسال عبر واتساب استخدم زر التقارير.", color = Brand.Muted, fontSize = 12.sp)
        }
        Panel {
            SectionTitle("أماكن العمل", Brand.Dark); Gap(8)
            names.forEachIndexed { i, n ->
                F("المكان ${i + 1}", n) { v -> names = names.toMutableList().also { it[i] = v }; p.placeNames = names }
                Gap(6)
            }
        }
        Panel {
            SectionTitle("الدوام", Brand.Dark); Gap(8)
            F("وقت اعتبار الغياب HH:mm", absent) { absent = it; Logic.parseHm(it)?.let { m -> p.absentAt = m } }
            Gap(8); Text("أيام العطلة", fontWeight = FontWeight.Medium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                days.forEach { (n, d) ->
                    FilterChip(selected = n in weekend, label = { Text(d) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Brand.Red.copy(alpha = 0.15f)),
                        onClick = { weekend = if (n in weekend) weekend - n else weekend + n; p.weekend = weekend })
                }
            }
        }
        Panel {
            SectionTitle("الأمان", Brand.Dark); Gap(8)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("تأكيد البصمة عند التسجيل", Modifier.weight(1f)); Switch(bio, { bio = it; p.biometric = it })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("التقاط صورة سيلفي مع كل تسجيل", Modifier.weight(1f)); Switch(selfie, { selfie = it; p.selfie = it })
            }
            Gap(6)
            F("رقم الإدارة السري (غيّره من 1234)", pin) { pin = it; if (it.length >= 4) p.adminPin = it }
        }
        Panel {
            SectionTitle("رسائل SMS للموظفين", Brand.Dark); Gap(8)
            F("قالب رسالة الحضور", inT) { inT = it; p.inTemplate = it }
            Gap(6)
            F("قالب رسالة الخروج", outT) { outT = it; p.outTemplate = it }
            Gap(6)
            Text("المتغيرات: {name} {place} {time} {shift} {note}", color = Brand.Muted, fontSize = 12.sp)
            Gap(4)
            Text("عند غياب الموظف يصله SMS ليرد عليه بعذره، فيُسجَّل العذر ويظهر في تقرير المدير العام.", color = Brand.Muted, fontSize = 12.sp)
        }
    }
}
