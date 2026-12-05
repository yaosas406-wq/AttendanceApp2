package com.attendance.app

import android.Manifest
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Brand.RedDeep.toArgb()
        val prefs = Prefs(this)
        if (prefs.firstDay.isEmpty()) prefs.firstDay = Logic.day(System.currentTimeMillis())
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {}
            .launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.RECEIVE_SMS, Manifest.permission.CAMERA))
        val wm = WorkManager.getInstance(this)
        wm.enqueueUniquePeriodicWork("absent", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<AbsentWorker>(15, TimeUnit.MINUTES).build())
        wm.enqueueUniquePeriodicWork("daily-report", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DailyReportWorker>(15, TimeUnit.MINUTES).build())
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                AppTheme { App(this) }
            }
        }
    }
}

@Composable
fun App(act: MainActivity) {
    val dao = remember { Db.get(act).dao() }
    val prefs = remember { Prefs(act) }
    var started by rememberSaveable { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var unlocked by remember { mutableStateOf(false) }
    var askPin by remember { mutableStateOf<Int?>(null) }
    val titles = listOf("تسجيل الحضور والانصراف", "لوحة اليوم", "إدارة الموظفين", "التقارير", "الإعدادات")
    val labels = listOf("تسجيل", "اليوم", "الموظفون", "التقارير", "الإعدادات")
    val icons = listOf(Icons.Filled.Fingerprint, Icons.Filled.Dashboard, Icons.Filled.People, Icons.Filled.Assessment, Icons.Filled.Settings)

    if (!started) {
        WelcomeScreen { started = true }
    } else {
        Scaffold(
            containerColor = Brand.Bg,
            topBar = { AppHeader(titles[tab]) },
            bottomBar = {
                NavigationBar(containerColor = Color.White) {
                    labels.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == i,
                            icon = { Icon(icons[i], contentDescription = t) },
                            label = { Text(t) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Brand.Red, selectedTextColor = Brand.Red,
                                indicatorColor = Brand.Red.copy(alpha = 0.12f),
                                unselectedIconColor = Brand.Muted, unselectedTextColor = Brand.Muted),
                            onClick = {
                                if (i == 0) { tab = 0; unlocked = false }   // العودة لشاشة التسجيل تقفل لوحة الإدارة
                                else if (unlocked) tab = i else askPin = i
                            })
                    }
                }
            }
        ) { pad ->
            Box(Modifier.padding(pad)) {
                when (tab) {
                    0 -> PunchScreen(act, dao, prefs)
                    1 -> TodayScreen(dao, prefs)
                    2 -> EmployeesScreen(act, dao, prefs)
                    3 -> ReportScreen(act, dao, prefs)
                    else -> SettingsScreen(prefs)
                }
            }
        }
        askPin?.let { target ->
            PinDialog("رقم الإدارة السري", "منطقة خاصة بالإدارة", {
                if (it == prefs.adminPin) { unlocked = true; tab = target; askPin = null; true } else false
            }, { askPin = null })
        }
    }
}
