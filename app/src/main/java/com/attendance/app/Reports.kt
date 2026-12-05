package com.attendance.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.provider.Telephony
import androidx.biometric.BiometricManager
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar

object Daily {
    fun norm(s: String) = s.filter { it.isDigit() }.takeLast(9)

    /** مدير المكان يسجل خروج موظف حضر ولم يبصم خروجاً، مع السبب */
    suspend fun managerExit(ctx: Context, dao: AttDao, prefs: Prefs, e: Employee, manager: String, reason: String): PunchResult {
        val now = System.currentTimeMillis(); val d = Logic.day(now); val m = Logic.minutes(now)
        val place = prefs.placeNames[e.place.coerceIn(0, 2)]
        val today = dao.punchesFor(e.id, d)
        if (today.none { it.type == "IN" }) return PunchResult("FAIL", e.name, place, "", "", false, "الموظف لم يسجل حضوره اليوم.")
        if (today.any { it.type == "OUT" }) return PunchResult("DONE", e.name, place, "", "", false, "تم تسجيل خروجه مسبقاً.")
        val early = (e.endMin - m).coerceAtLeast(0)
        dao.addPunch(Punch(employeeId = e.id, time = now, type = "OUT", earlyMin = early, day = d, reason = reason, byManager = manager))
        val sms = "${e.name}، تم تسجيل خروجك من $place الساعة ${Logic.hm(now)} بواسطة $manager. السبب: $reason"
        return PunchResult("OUT", e.name, place, Logic.hm(now), if (early > 0) "خروج مبكر $early دقيقة" else "",
            Sms.send(ctx, e.phone, sms), "السبب: $reason")
    }

    /** يحفظ عذر غياب اليوم (يُهمل إن كان الموظف قد حضر) */
    suspend fun setExcuse(dao: AttDao, e: Employee, text: String): Boolean {
        val now = System.currentTimeMillis(); val d = Logic.day(now)
        val today = dao.punchesFor(e.id, d)
        if (today.any { it.type == "IN" }) return false
        val reason = text.trim().take(300)
        val ab = today.firstOrNull { it.type == "ABSENT" }
        if (ab != null) dao.setReason(ab.id, reason)
        else dao.addPunch(Punch(employeeId = e.id, time = now, type = "ABSENT", day = d, reason = reason))
        return true
    }

    /** رسالة SMS واردة من رقم موظف تُعد عذراً */
    suspend fun saveExcuse(ctx: Context, from: String, body: String): Boolean {
        val key = norm(from); if (key.length < 7) return false
        val dao = Db.get(ctx).dao()
        val e = dao.employeesNow().firstOrNull { norm(it.phone) == key } ?: return false
        val ok = setExcuse(dao, e, body)
        if (ok) Sms.send(ctx, e.phone, "${e.name}، تم استلام عذرك وإرساله للإدارة.")
        return ok
    }

    /** نص التقرير للمدير العام. final=true للتقرير الختامي بعد منتصف الليل */
    suspend fun dailyReport(dao: AttDao, prefs: Prefs, day: String, final: Boolean): String {
        val places = prefs.placeNames
        val emps = dao.employeesNow()
        val ps = dao.punchesOfDayNow(day)
        var present = 0; var late = 0; var absent = 0
        val sb = StringBuilder("تقرير الحضور ${if (final) "النهائي" else "(حتى الآن)"} ليوم $day\n${Brand.NAME}\n")
        places.forEachIndexed { idx, pn ->
            val list = emps.filter { it.place == idx }
            if (list.isEmpty()) return@forEachIndexed
            sb.append("\n$pn:\n")
            list.forEach { e ->
                val mine = ps.filter { it.employeeId == e.id }
                val i = mine.firstOrNull { it.type == "IN" }; val o = mine.firstOrNull { it.type == "OUT" }
                val ab = mine.firstOrNull { it.type == "ABSENT" }
                if (i != null) {
                    present++; if (i.lateMin > 0) late++
                    sb.append("• ${e.name}: حضر ${Logic.hm(i.time)}")
                    if (i.lateMin > 0) sb.append(" (تأخير ${i.lateMin}د)")
                    if (o != null) {
                        sb.append("، انصرف ${Logic.hm(o.time)}")
                        o.byManager?.let { sb.append(" بإذن $it") }
                        o.reason?.let { sb.append(" (السبب: $it)") }
                    } else sb.append("، لم يسجل خروجاً")
                } else if (final || ab != null) {
                    absent++
                    sb.append("• ${e.name}: غائب")
                    ab?.reason?.let { sb.append(" - العذر: $it") }
                } else sb.append("• ${e.name}: لم يسجل بعد")
                sb.append("\n")
            }
        }
        sb.append("\nالإجمالي: حضور $present • تأخير $late • غياب $absent")
        return sb.toString()
    }
}

/** يعمل كل 15 دقيقة؛ بعد منتصف الليل يغلق اليوم السابق ويرسل التقرير النهائي للمدير العام (SMS) مرة واحدة */
class DailyReportWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val prefs = Prefs(applicationContext); val dao = Db.get(applicationContext).dao()
        val now = System.currentTimeMillis()
        if (Logic.minutes(now) < prefs.reportAt) return Result.success()
        val y = Calendar.getInstance().apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, -1) }
        val yDay = Logic.day(y.timeInMillis)
        if (prefs.lastReportDay == yDay) return Result.success()
        if ((prefs.firstDay.isNotEmpty() && yDay < prefs.firstDay) || y.get(Calendar.DAY_OF_WEEK) in prefs.weekend) {
            prefs.lastReportDay = yDay; return Result.success()
        }
        // إغلاق اليوم: من لم يسجل أي حركة يُعد غائباً
        dao.employeesNow().forEach { e ->
            if (dao.punchesFor(e.id, yDay).isEmpty())
                dao.addPunch(Punch(employeeId = e.id, time = y.timeInMillis, type = "ABSENT", day = yDay))
        }
        if (prefs.gmPhone.isBlank()) { prefs.lastReportDay = yDay; return Result.success() }
        if (Sms.send(applicationContext, prefs.gmPhone, Daily.dailyReport(dao, prefs, yDay, true))) prefs.lastReportDay = yDay
        return Result.success()
    }
}

/** يستقبل رسائل الموظفين النصية ويعدّها عذر غياب */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val from = msgs.firstOrNull()?.originatingAddress ?: return
        val body = msgs.joinToString("") { it.messageBody ?: "" }.trim()
        if (body.isEmpty()) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try { Daily.saveExcuse(ctx.applicationContext, from, body) } finally { pending.finish() }
        }
    }
}

/** يفتح شاشة تسجيل البصمة في إعدادات الجوال (التطبيق لا يستطيع حفظ البصمات بنفسه) */
fun openFingerprintEnroll(ctx: Context) {
    val i = if (Build.VERSION.SDK_INT >= 30)
        Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BiometricManager.Authenticators.BIOMETRIC_STRONG)
    else Intent(Settings.ACTION_SECURITY_SETTINGS)
    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (e: Exception) {
        ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
