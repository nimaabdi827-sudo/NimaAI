package ai.nima.realestate

import android.graphics.Bitmap
import android.widget.Button
import android.widget.ImageView
import android.widget.EditText
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.OffsetDateTime

@RunWith(AndroidJUnit4::class)
class NimaSmokeTest {
    @Test fun launchesNativeScreenWithOwnLogoAndUsableKeyboard() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("settings put secure show_ime_with_hard_keyboard 1")).use { it.readBytes() }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // A cold API-35 emulator may leave a Quickstep ANR over the tested app.
            // Stop only that emulator launcher; never suppress NIMA's own errors.
            android.os.ParcelFileDescriptor.AutoCloseInputStream(instrumentation.uiAutomation.executeShellCommand("am force-stop com.android.launcher3")).use { it.readBytes() }
            var focused = false
            repeat(20) {
                scenario.onActivity { focused = it.hasWindowFocus() }
                if (!focused) Thread.sleep(100)
            }
            assertTrue("NIMA's window must have focus before testing input", focused)
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                assertNotNull(root.findViewWithTag<ImageView>("nima_avatar").drawable)
                assertNotNull(root.findViewWithTag<ImageView>("nima_logo").drawable)
                assertTrue(root.findViewWithTag<Button>("nima_voice").isEnabled)
                root.findViewWithTag<EditText>("nima_input").setText("درخواست من")
                assertEquals("درخواست من", root.findViewWithTag<EditText>("nima_input").text.toString())
                val edit = root.findViewWithTag<EditText>("nima_input")
                edit.requestFocus()
                edit.postDelayed({ activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(edit, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT) }, 300)
                assertNotNull(activity.packageManager.getApplicationIcon(activity.packageName))
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(700)
            val point = IntArray(2)
            scenario.onActivity { activity ->
                val edit = activity.window.decorView.findViewWithTag<EditText>("nima_input")
                edit.getLocationOnScreen(point)
                point[0] += edit.width / 2; point[1] += edit.height / 2
            }
            val now = android.os.SystemClock.uptimeMillis()
            instrumentation.uiAutomation.injectInputEvent(android.view.MotionEvent.obtain(now, now, android.view.MotionEvent.ACTION_DOWN, point[0].toFloat(), point[1].toFloat(), 0), true)
            instrumentation.uiAutomation.injectInputEvent(android.view.MotionEvent.obtain(now, now + 30, android.view.MotionEvent.ACTION_UP, point[0].toFloat(), point[1].toFloat(), 0), true)
            var imeVisible = false
            repeat(15) {
                scenario.onActivity { activity ->
                    if (android.os.Build.VERSION.SDK_INT >= 30) {
                        activity.window.insetsController?.show(android.view.WindowInsets.Type.ime())
                        imeVisible = activity.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.ime())
                    }
                }
                if (!imeVisible) Thread.sleep(200)
            }
            val beforeAssertions = instrumentation.uiAutomation.takeScreenshot()
            File(instrumentation.targetContext.cacheDir, "NIMA-QA.png").outputStream().use { beforeAssertions.compress(Bitmap.CompressFormat.PNG, 100, it) }
            scenario.onActivity { activity ->
                if (android.os.Build.VERSION.SDK_INT >= 30) assertTrue("The software keyboard must actually be open", activity.window.decorView.rootWindowInsets.isVisible(android.view.WindowInsets.Type.ime()))
                val send = activity.window.decorView.findViewWithTag<Button>("nima_send")
                val bounds = android.graphics.Rect()
                assertTrue("Send must remain visible with the keyboard open", send.getGlobalVisibleRect(bounds))
                assertTrue(bounds.height() > 0)
            }
            val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, "NIMA-QA.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            scenario.recreate()
            scenario.onActivity { assertNotNull(it.window.decorView.findViewWithTag<Button>("nima_voice")) }
        }
    }
    @Test fun notesPersistAndPastReminderCannotBeReportedAsScheduled() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.getSharedPreferences("nima_actions", 0).edit().clear().commit()
        val actions = LocalActions(context)
        assertTrue(actions.saveNote("یادداشت آزمون").getBoolean("saved"))
        assertEquals("یادداشت آزمون", LocalActions(context).notes().getJSONObject(0).getString("text"))
        try { actions.schedule("گذشته", OffsetDateTime.now().minusDays(1).toString()); fail("Past reminder must fail") } catch (_: IllegalArgumentException) { }
        assertEquals(0, actions.reminders().length())
        if (android.os.Build.VERSION.SDK_INT >= 33) android.os.ParcelFileDescriptor.AutoCloseInputStream(InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("pm grant ai.nima.realestate android.permission.POST_NOTIFICATIONS")).use { it.readBytes() }
        val future = actions.schedule("یادآوری آزمون", OffsetDateTime.now().plusMinutes(10).toString())
        assertTrue(future.getBoolean("scheduled"))
        val row = actions.reminders().getJSONObject(0)
        val id = row.getInt("id")
        ReminderReceiver().onReceive(context, android.content.Intent(context, ReminderReceiver::class.java).putExtra("id", id))
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        repeat(10) { if (manager.activeNotifications.none { it.id == id }) Thread.sleep(100) }
        assertTrue(manager.activeNotifications.any { it.id == id })
        assertEquals(0, actions.reminders().length())
        manager.cancel(id)
        context.getSystemService(android.app.AlarmManager::class.java).cancel(LocalActions.pending(context, row))
        context.getSharedPreferences("nima_actions", 0).edit().clear().commit()
    }
}
