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
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                val root = activity.window.decorView
                assertNotNull(root.findViewWithTag<ImageView>("nima_avatar").drawable)
                assertNotNull(root.findViewWithTag<ImageView>("nima_logo").drawable)
                assertTrue(root.findViewWithTag<Button>("nima_voice").isEnabled)
                root.findViewWithTag<EditText>("nima_input").setText("درخواست من")
                assertEquals("درخواست من", root.findViewWithTag<EditText>("nima_input").text.toString())
                val edit = root.findViewWithTag<EditText>("nima_input")
                edit.requestFocus()
                activity.getSystemService(android.view.inputmethod.InputMethodManager::class.java).showSoftInput(edit, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                assertNotNull(activity.packageManager.getApplicationIcon(activity.packageName))
            }
            InstrumentationRegistry.getInstrumentation().waitForIdleSync()
            Thread.sleep(1000)
            scenario.onActivity { activity ->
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
        if (android.os.Build.VERSION.SDK_INT >= 33) InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("pm grant ai.nima.realestate android.permission.POST_NOTIFICATIONS").close()
        val future = actions.schedule("یادآوری آزمون", OffsetDateTime.now().plusMinutes(10).toString())
        assertTrue(future.getBoolean("scheduled"))
        val row = actions.reminders().getJSONObject(0)
        val id = row.getInt("id")
        ReminderReceiver().onReceive(context, android.content.Intent(context, ReminderReceiver::class.java).putExtra("id", id))
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        assertTrue(manager.activeNotifications.any { it.id == id })
        assertEquals(0, actions.reminders().length())
        manager.cancel(id)
        context.getSystemService(android.app.AlarmManager::class.java).cancel(LocalActions.pending(context, row))
        context.getSharedPreferences("nima_actions", 0).edit().clear().commit()
    }
}
