package com.imjeex.masar

import android.app.NotificationManager
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.imjeex.masar.data.Prefs
import com.imjeex.masar.logic.Clock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** On a phone, with everything moving: first opening, a day, and a session that ends while the app is away. */
@RunWith(AndroidJUnit4::class)
@org.junit.FixMethodOrder(org.junit.runners.MethodSorters.NAME_ASCENDING)
class PhoneTest {
    private val ins = InstrumentationRegistry.getInstrumentation(); private val ui = UiDevice.getInstance(ins); private val ctx = ins.targetContext; private val app get() = ctx.app
    /** The emulator's own home screen sometimes stops answering and lays a question over everything; and after a scroll the tool can go on reading an old copy of the page, which is thrown away here. */
    private fun wait(text: String) = ui.wait(Until.findObject(By.text(text)), 10_000) ?: run { ui.findObject(By.text("Wait"))?.click(); ins.uiAutomation.apply { serviceInfo = serviceInfo }; ui.wait(Until.findObject(By.text(text)), 20_000) }
    private fun find(text: String) = wait(text) ?: throw AssertionError("not on the screen: $text").also { shot("missing") }
    private fun shot(name: String) { val d = File(ctx.getExternalFilesDir(null), "shots").apply { mkdirs() }; ui.takeScreenshot(File(d, "$name.png")) }
    private fun open() { ctx.startActivity(ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK)) }

    @Test fun a_firstDay() {
        open(); find("التالي"); Thread.sleep(2500); shot("01_welcome"); find("التالي").click(); find("بداية يومك"); find("التالي").click()
        find("قراءة").click(); find("مشي").click(); find("التالي").click(); find("المجالات اللي تتعلمها"); find("إكسل").click(); find("ندخل القرية").click()
        find("عادات اليوم"); Thread.sleep(1500); shot("02_today"); find("قراءة").click(); find("1 من 2"); Thread.sleep(1500); shot("03_done")
        // it draws while nobody touches it, and quickly enough
        ui.executeShellCommand("dumpsys gfxinfo ${ctx.packageName} reset"); Thread.sleep(6000)
        val g = ui.executeShellCommand("dumpsys gfxinfo ${ctx.packageName}"); File(ctx.getExternalFilesDir(null), "shots/gfx.txt").writeText(g.lines().take(40).joinToString("\n"))
        assertTrue("drew only: $g", Regex("Total frames rendered: (\\d+)").find(g)!!.groupValues[1].toInt() > 20)
    }

    /** The line about the day is the lowest thing on the page: it has to come up over the keyboard. */
    @Test fun aa_theKeyboardDoesNotHideTheLine() {
        open(); find("عادات اليوم"); for (n in 0..5) if (ui.findObject(By.text("زين")) == null) { ui.wait(Until.findObject(By.scrollable(true)), 5000).scroll(androidx.test.uiautomator.Direction.DOWN, 1f); Thread.sleep(600); ins.uiAutomation.apply { serviceInfo = serviceInfo } }; find("زين").click(); Thread.sleep(1200)
        ui.wait(Until.findObject(By.scrollable(true)), 5000).scroll(androidx.test.uiautomator.Direction.DOWN, 3f); find("الثالثة").click()
        ins.uiAutomation.apply { serviceInfo = serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }
        val keys = android.graphics.Rect(); val until = Clock.now() + 40_000     // the first keyboard of a new phone is slow to come
        while (keys.height() < 400 && Clock.now() < until) { Thread.sleep(1000); ins.uiAutomation.windows.firstOrNull { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }?.getBoundsInScreen(keys) }
        Thread.sleep(4000); shot("07_keyboard"); val field = ui.wait(Until.findObject(By.focused(true)), 5000)!!.visibleBounds
        ins.uiAutomation.windows.first { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }.getBoundsInScreen(keys); File(ctx.getExternalFilesDir(null), "shots/keyboard.txt").writeText("line $field keyboard $keys screen ${ui.displayHeight}")
        assertTrue("a real keyboard: $keys", keys.height() in 400..1600); assertTrue("line $field under keyboard $keys", field.bottom <= keys.top + 8); ui.pressBack()
    }

    @Test fun b_sessionEndsWhileAway() {
        runBlocking { app.prefs { Prefs(true, "مجيد", fields = listOf("إكسل")) } }
        ui.executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS")
        open(); find("التعلّم").click(); find("ابدأ جلسة"); runBlocking { app.startSession("إكسل", 62).join() }; find("وقفة"); Thread.sleep(1500); shot("04_going"); ui.pressHome(); Thread.sleep(3000)
        val until = Clock.now() + 90_000; val nm = ctx.getSystemService(NotificationManager::class.java); assertEquals("the time that is left stands there while he is away", listOf(9), nm.activeNotifications.map { it.id })
        while (nm.activeNotifications.none { it.id == 1 } && Clock.now() < until) Thread.sleep(300)
        Thread.sleep(1500); assertEquals("told once, and the countdown is gone", listOf(1), nm.activeNotifications.map { it.id })
        val s = runBlocking { app.dao.sessionList() }; assertEquals(1, s.size); assertTrue(s[0].candle && s[0].seconds == 62)
        ui.openNotification(); find("نورت شمعة بطريقك"); shot("05_notice"); find("نورت شمعة بطريقك").click(); find("مبروك"); Thread.sleep(700); shot("06a_prize"); Thread.sleep(2500); shot("06b_prize"); find("كمّل").click(); find("خلصتها كلها"); Thread.sleep(1500); shot("06_lit")
    }

    /** As he did it: an appointment for the next minute, the phone locked and the app put away. It comes at its time, with a sound; and as an alarm it rings over the lock until it is stopped. */
    @Test fun e_aMinuteBefore() {
        runBlocking { app.prefs { Prefs(true, "مجيد", fields = listOf("إكسل"), kinds = 2) } }; ui.executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS"); val nm = ctx.getSystemService(NotificationManager::class.java); nm.cancelAll(); open(); find("اليوم")
        fun next(): java.time.ZonedDateTime { var z = java.time.ZonedDateTime.now(Clock.zone); while (z.second !in 15..45) { Thread.sleep(500); z = java.time.ZonedDateTime.now(Clock.zone) }; return z.plusMinutes(1).withSecond(0).withNano(0) }
        fun set(id: Long, name: String, z: java.time.ZonedDateTime, alarm: Boolean) = runBlocking { app.saveEvent(com.imjeex.masar.data.Event(id, name, z.toLocalDate().toEpochDay(), com.imjeex.masar.data.partOf(z.hour * 60 + z.minute), z.hour * 60 + z.minute, alarm = alarm)).join() }
        var z = next(); set(71, "بعد دقيقة", z, false); ui.pressHome(); ui.sleep(); var until = Clock.now() + 90_000; while (nm.activeNotifications.none { it.tag == "event" } && Clock.now() < until) Thread.sleep(300)
        val n = nm.activeNotifications.first { it.tag == "event" }; assertTrue("on time", Clock.now() - z.toInstant().toEpochMilli() < 10_000); assertEquals("بعد دقيقة", n.notification.extras.getString("android.title")); assertTrue(nm.getNotificationChannel(n.notification.channelId).let { it.importance == NotificationManager.IMPORTANCE_HIGH && it.sound != null && it.shouldVibrate() }); ui.wakeUp(); Thread.sleep(1500); shot("18_locked"); nm.cancelAll()
        z = next(); set(72, "منبه الدواء", z, true); ui.sleep(); until = Clock.now() + 90_000; while (RingService.now.value.isEmpty() && Clock.now() < until) Thread.sleep(300); assertEquals(1, RingService.now.value.size); val audio = ctx.getSystemService(android.media.AudioManager::class.java)
        fun rings() = audio.activePlaybackConfigurations.any { it.audioAttributes.usage == android.media.AudioAttributes.USAGE_ALARM }
        until = Clock.now() + 10_000; while (!rings() && Clock.now() < until) Thread.sleep(200); assertTrue("it is heard", rings()); Thread.sleep(6000); assertTrue("and goes on", rings()); assertTrue("the screen has come on", ui.isScreenOn); shot("19_alarm"); find("وقّفه").click(); until = Clock.now() + 8000; while ((rings() || RingService.now.value.isNotEmpty()) && Clock.now() < until) Thread.sleep(200); assertTrue("silent", !rings() && RingService.now.value.isEmpty())
        ui.wakeUp(); ui.executeShellCommand("wm dismiss-keyguard"); Thread.sleep(800); ui.pressHome()
    }

    /** The new pages, and an appointment that is really announced while the app is away. */
    @Test fun d_week() {
        runBlocking { app.prefs { Prefs(true, "مجيد", fields = listOf("إكسل"), kinds = 2) } }; ui.executeShellCommand("pm grant ${ctx.packageName} android.permission.POST_NOTIFICATIONS")
        val z = java.time.ZonedDateTime.now(Clock.zone).plusMinutes(2); val nm = ctx.getSystemService(NotificationManager::class.java); nm.cancelAll()
        open(); find("أنا").click(); find("الأسبوع"); Thread.sleep(1500); shot("12_me"); find("الأسبوع").click(); find("مراجعة الأسبوع"); runBlocking { app.saveEvent(com.imjeex.masar.data.Event(1, "تجربة موعد", z.toLocalDate().toEpochDay(), com.imjeex.masar.data.partOf(z.hour * 60 + z.minute), z.hour * 60 + z.minute)).join() }; assertNotNull("the appointment in its place", wait("تجربة موعد") ?: ui.findObject(By.textContains("تجربة موعد")) ?: ui.findObject(By.descContains("تجربة موعد"))); shot("13_week"); ui.pressHome()
        val until = Clock.now() + 200_000; while (nm.activeNotifications.none { it.tag == "event" } && Clock.now() < until) Thread.sleep(500)
        val n = nm.activeNotifications.first { it.tag == "event" }.notification.extras; assertEquals("تجربة موعد", n.getString("android.title")); assertTrue("${n.getCharSequence("android.text")}", n.getCharSequence("android.text").toString().startsWith("بدأ"))
        ui.openNotification(); find("تجربة موعد"); Thread.sleep(1000); shot("14_reminder"); val act = nm.activeNotifications.first { it.tag == "event" }.notification.actions; assertEquals(2, act.size); find("تجربة موعد").click(); find("مراجعة الأسبوع"); ui.pressBack(); act[0].actionIntent.send(); val went = Clock.now() + 15_000; while (runBlocking { app.dao.eventDoneList() }.isEmpty() && Clock.now() < went) Thread.sleep(300); assertEquals("done from the notice", 1, runBlocking { app.dao.eventDoneList() }.size); find("كتبي").click(); find("أضف كتاب"); shot("15_books"); find("أنا").click(); find("التنفس").click(); find("تنفّس معي"); find("ابدأ").click(); Thread.sleep(3500); shot("16_breath"); assertNotNull(find("شهيق")); ui.pressBack()
        runBlocking { app.prefs { it.copy(scene = 5) } }; find("اليوم").click(); find("مطر خفيف على الجبل"); Thread.sleep(2500); shot("17_rain"); runBlocking { app.prefs { it.copy(scene = 0) } }
    }

    /** The money pages with a real keyboard: a first salary, a line read and kept, and a bill. */
    @Test fun c_money() {
        runBlocking { app.prefs { Prefs(true, "مجيد", fields = listOf("إكسل"), salary = 7500, payday = java.time.LocalDate.now().plusDays(20).dayOfMonth) } }     // the salary has just come
        open(); find("الميزانية").click(); find("نزل الراتب"); Thread.sleep(1500); shot("08_salary"); find("نزل الراتب").click(); find("تأكيد"); Thread.sleep(800); shot("08b_sure"); find("تأكيد").click(); find("آمن للصرف لين الراتب"); Thread.sleep(1500); shot("09_money")
        find("اكتب مثل: قهوة 15 وبنزين 50").click(); Thread.sleep(3000); ui.wait(Until.findObject(By.focused(true)), 5000).text = "قهوة 15 وبنزين 50"; find("سجّلها كلها"); Thread.sleep(1500); shot("10_quick"); find("سجّلها كلها").click()
        find("7,435"); assertEquals(2, runBlocking { app.dao.spendList() }.size); Thread.sleep(1500); shot("11_kept")
        // a long sheet: while he types in it, what keeps it stands over the keys
        find("سجل المصاريف").click(); Thread.sleep(1500); shot("12_log"); for (n in 0..4) if (ui.wait(Until.findObject(By.text("التاريخ")), 3000) == null) runCatching { find("بنزين").click() }     // the page may still be on its way
        find("التاريخ"); Thread.sleep(1200); find("ملاحظة (اختياري)").click(); Thread.sleep(5000); shot("13_over_the_keys")
        ins.uiAutomation.apply { serviceInfo = serviceInfo.apply { flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS } }; val keys = android.graphics.Rect(); ins.uiAutomation.windows.first { it.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD }.getBoundsInScreen(keys)
        val save = find("احفظ").visibleBounds; assertTrue("save $save over the keys $keys", keys.height() in 400..1600 && save.bottom <= keys.top + 8); find("احفظ").click(); Thread.sleep(1500); shot("14_log")
        // the month as a file in the phone's own downloads; taken out again it is the same file, and not a second one
        val x = runBlocking { app.dao.monthList() }.single(); repeat(2) { assertTrue("saved", runBlocking { app.exportMonths(listOf(x.id)) }) }; val all = android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val files = ctx.contentResolver.query(all, arrayOf("_display_name", "relative_path", "_id"), null, null, null)!!.use { q -> generateSequence { if (q.moveToNext()) Triple(q.getString(0), q.getString(1), q.getLong(2)) else null }.toList() }
        assertEquals("$files", listOf("${monthName(x)}.xlsx" to "Download/مسار/"), files.map { it.first to it.second }); val names = java.util.zip.ZipInputStream(ctx.contentResolver.openInputStream(android.content.ContentUris.withAppendedId(all, files.single().third))!!).use { z -> generateSequence { z.nextEntry?.name }.toList() }; assertTrue("$names", "xl/workbook.xml" in names)
    }
}
