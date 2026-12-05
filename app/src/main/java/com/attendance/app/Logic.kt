package com.attendance.app

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.text.SimpleDateFormat
import java.util.*
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

private val DEFAULT_PLACES = listOf("المخزن", "الفرع الأول", "الفرع الثاني")

class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)
    var absentAt: Int
        get() = sp.getInt("absentAt", 600)            // 10:00
        set(v) = sp.edit().putInt("absentAt", v).apply()
    var weekend: Set<Int>
        get() = sp.getString("weekend", "6")!!.split(",").mapNotNull { it.toIntOrNull() }.toSet() // 6 = الجمعة
        set(v) = sp.edit().putString("weekend", v.joinToString(",")).apply()
    var selfie: Boolean
        get() = sp.getBoolean("selfie", true)
        set(v) = sp.edit().putBoolean("selfie", v).apply()
    var biometric: Boolean
        get() = sp.getBoolean("biometric", true)
        set(v) = sp.edit().putBoolean("biometric", v).apply()
    var adminPin: String
        get() = sp.getString("adminPin", "1234")!!
        set(v) = sp.edit().putString("adminPin", v).apply()
    var gmPhone: String
        get() = sp.getString("gm", "")!!
        set(v) = sp.edit().putString("gm", v.trim()).apply()
    var reportAt: Int
        get() = sp.getInt("reportAt", 5)              // 00:05
        set(v) = sp.edit().putInt("reportAt", v).apply()
    var lastReportDay: String
        get() = sp.getString("lastReport", "")!!
        set(v) = sp.edit().putString("lastReport", v).apply()
    var firstDay: String
        get() = sp.getString("firstDay", "")!!
        set(v) = sp.edit().putString("firstDay", v).apply()
    var placeNames: List<String>
        get() {
            val l = sp.getString("places", null)?.split("|") ?: emptyList()
            return List(3) { i -> l.getOrNull(i)?.takeIf { it.isNotBlank() } ?: DEFAULT_PLACES[i] }
        }
        set(v) = sp.edit().putString("places", v.joinToString("|") { it.replace("|", " ") }).apply()
    var inTemplate: String
        get() = sp.getString("inT", "{name}، تم تسجيل حضورك في {place} الساعة {time}. موعد دوامك {shift}.{note}")!!
        set(v) = sp.edit().putString("inT", v).apply()
    var outTemplate: String
        get() = sp.getString("outT", "{name}، تم تسجيل خروجك من {place} الساعة {time}. موعد انتهاء دوامك {shift}.{note}")!!
        set(v) = sp.edit().putString("outT", v).apply()
}

object Sms {
    /** true = سُلّمت الرسالة لنظام الإرسال (لا يعني التأكد من وصولها) */
    fun send(ctx: Context, phone: String, text: String): Boolean = try {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) false
        else {
            val sm = if (Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            sm.sendMultipartTextMessage(phone, null, sm.divideMessage(text), null, null)
            true
        }
    } catch (e: Exception) { false }
}

/** kind: IN / OUT / DONE (مسجل مسبقاً) / FAIL */
data class PunchResult(
    val kind: String, val name: String, val place: String, val time: String,
    val note: String, val smsSent: Boolean, val msg: String
)

data class MonthRow(val name: String, val place: Int, val present: Int, val late: Int, val absent: Int, val lateMin: Int)

object Logic {
    private val HELLO = listOf(
        "يومك مليء بالفرص، ابدأه بروح الإتقان",
        "نجاح المؤسسة يبدأ من التزامك وإخلاصك",
        "الالتزام بالمواعيد أول خطوات النجاح",
        "عملك المتقن اليوم هو سمعتنا غداً",
        "ابتسامتك وجهدك يصنعان الفرق",
        "التميّز عادة نصنعها كل يوم",
        "شكراً لأنك جزء من فريقنا، وجودك يصنع الفرق",
        "أنجز عملك اليوم بإتقان، فالإتقان أمانة",
        "الفريق القوي يبدأ بفرد ملتزم مثلك",
        "كل يوم فرصة جديدة لتكون أفضل من الأمس"
    )
    private val BYE = listOf(
        "شكراً لجهدك اليوم، نراك غداً بإذن الله",
        "تعبك مقدَّر، عُد إلى أهلك سالماً",
        "أحسنت اليوم، استرح واستعد ليوم جديد",
        "بارك الله في جهدك، يوم موفّق إن شاء الله"
    )

    fun motivation(kind: String, seed: Int): String {
        val l = if (kind == "OUT") BYE else HELLO
        val d = Calendar.getInstance().get(Calendar.DAY_OF_YEAR)
        return l[(d + seed) % l.size]
    }

    fun greeting(): String = if (Calendar.getInstance().get(Calendar.HOUR_OF_DAY) < 12) "صباح الخير" else "مساء الخير"

    fun day(t: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(t))
    fun hm(t: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(t))
    fun minutes(t: Long): Int { val c = Calendar.getInstance(); c.timeInMillis = t; return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE) }
    fun hhmm(m: Int): String = "%02d:%02d".format(Locale.US, m / 60, m % 60)
    fun parseHm(s: String): Int? {
        val p = s.trim().split(":"); if (p.size != 2) return null
        val h = p[0].toIntOrNull() ?: return null; val m = p[1].toIntOrNull() ?: return null
        return if (h in 0..23 && m in 0..59) h * 60 + m else null
    }
    fun shiftMonth(m: String, d: Int): String {
        val f = SimpleDateFormat("yyyy-MM", Locale.US)
        val c = Calendar.getInstance(); c.time = f.parse(m) ?: Date(); c.add(Calendar.MONTH, d)
        return f.format(c.time)
    }

    private fun fill(t: String, name: String, place: String, time: String, shift: String, note: String) =
        t.replace("{name}", name).replace("{place}", place).replace("{time}", time).replace("{shift}", shift).replace("{note}", note)

    /** يسجل حضور أو خروج الموظف ويرسل SMS */
    suspend fun punch(ctx: Context, dao: AttDao, p: Prefs, e: Employee, selfie: String?): PunchResult {
        val now = System.currentTimeMillis(); val d = day(now); val m = minutes(now)
        val place = p.placeNames[e.place.coerceIn(0, 2)]
        val today = dao.punchesFor(e.id, d)
        if (today.any { it.type == "OUT" })
            return PunchResult("DONE", e.name, place, "", "", false, "سبق تسجيل حضورك وخروجك اليوم.")
        val sms: String; val kind: String; val note: String
        if (today.none { it.type == "IN" }) {
            val late = if (m > e.startMin + e.graceMin) m - e.startMin else 0
            dao.addPunch(Punch(employeeId = e.id, time = now, type = "IN", lateMin = late, selfie = selfie, day = d))
            kind = "IN"; note = if (late > 0) "متأخر $late دقيقة" else "في الموعد"
            sms = fill(p.inTemplate, e.name, place, hm(now), hhmm(e.startMin), if (late > 0) " (تأخير $late د)" else "")
        } else {
            val early = (e.endMin - m).coerceAtLeast(0)
            dao.addPunch(Punch(employeeId = e.id, time = now, type = "OUT", earlyMin = early, selfie = selfie, day = d))
            kind = "OUT"; note = if (early > 0) "خروج مبكر $early دقيقة" else ""
            sms = fill(p.outTemplate, e.name, place, hm(now), hhmm(e.endMin), if (early > 0) " (خروج مبكر $early د)" else "")
        }
        return PunchResult(kind, e.name, place, hm(now), note, Sms.send(ctx, e.phone, sms), "")
    }

    suspend fun summary(dao: AttDao, month: String): List<MonthRow> {
        val emps = dao.employeesNow().associateBy { it.id }
        return dao.punchesOfMonth(month).groupBy { it.employeeId }.mapNotNull { (id, list) ->
            val e = emps[id] ?: return@mapNotNull null
            var present = 0; var late = 0; var absent = 0; var lateMin = 0
            list.groupBy { it.day }.values.forEach { l ->
                val i = l.firstOrNull { it.type == "IN" }
                if (i != null) { present++; if (i.lateMin > 0) { late++; lateMin += i.lateMin } }
                else if (l.any { it.type == "ABSENT" }) absent++
            }
            MonthRow(e.name, e.place, present, late, absent, lateMin)
        }.sortedWith(compareBy({ it.place }, { it.name }))
    }

    suspend fun csv(dao: AttDao, month: String, places: List<String>): String {
        val emps = dao.employeesNow().associateBy { it.id }
        val sb = StringBuilder("\uFEFFالموظف,المكان,التاريخ,الحالة,الحضور,الخروج,تأخير (د),خروج مبكر (د)\n")
        dao.punchesOfMonth(month).groupBy { it.employeeId to it.day }.toList()
            .sortedWith(compareBy({ it.first.second }, { emps[it.first.first]?.name ?: "" }))
            .forEach { (k, list) ->
                val e = emps[k.first] ?: return@forEach
                val i = list.firstOrNull { it.type == "IN" }; val o = list.firstOrNull { it.type == "OUT" }
                val status = when { i == null -> "غياب"; i.lateMin > 0 -> "تأخير"; else -> "حاضر" }
                sb.append("\"${e.name}\",${places[e.place.coerceIn(0, 2)]},${k.second},$status,${i?.let { hm(it.time) } ?: ""},${o?.let { hm(it.time) } ?: ""},${i?.lateMin ?: 0},${o?.earlyMin ?: 0}\n")
            }
        return sb.toString()
    }
}

/** تأكيد البصمة ثم صورة السيلفي ثم التسجيل */
suspend fun runPunch(act: FragmentActivity, dao: AttDao, prefs: Prefs, e: Employee): PunchResult {
    if (prefs.biometric) {
        val ok = suspendCoroutine<Boolean> { c -> Bio.auth(act, { c.resume(true) }, { c.resume(false) }) }
        if (!ok) return PunchResult("FAIL", e.name, "", "", "", false, "لم يتم تأكيد البصمة، لم يُسجَّل شيء.")
    }
    val camOk = ContextCompat.checkSelfPermission(act, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val selfie = if (prefs.selfie && camOk) Selfie.capture(act) else null
    return Logic.punch(act, dao, prefs, e, selfie)
}

/** يعمل كل 15 دقيقة: بعد وقت الغياب يسجل غياب من لم يسجل ويرسل له SMS */
class AbsentWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val dao = Db.get(applicationContext).dao(); val prefs = Prefs(applicationContext)
        val now = System.currentTimeMillis()
        if (Calendar.getInstance().get(Calendar.DAY_OF_WEEK) in prefs.weekend) return Result.success()
        if (Logic.minutes(now) < prefs.absentAt) return Result.success()
        val d = Logic.day(now)
        dao.employeesNow().forEach { e ->
            if (dao.punchesFor(e.id, d).isEmpty()) {
                dao.addPunch(Punch(employeeId = e.id, time = now, type = "ABSENT", day = d))
                Sms.send(applicationContext, e.phone, "${e.name}، تم تسجيل غيابك اليوم. لإرسال عذرك ردّ على هذه الرسالة بنص العذر.")
            }
        }
        return Result.success()
    }
}
