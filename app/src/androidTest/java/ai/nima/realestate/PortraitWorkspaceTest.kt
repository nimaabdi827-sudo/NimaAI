package ai.nima.realestate
import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class PortraitWorkspaceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun capture(name: String) {
        rule.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        File(instrumentation.targetContext.filesDir, name).outputStream().use {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        bitmap.recycle()
    }
    @Test fun portraitPersianInputGenerationApprovalAndHistoryWork() {
        rule.onNodeWithTag("nima-avatar").assertIsDisplayed()
        capture("nima-home.png")
        rule.onNodeWithTag("brief-محله").performScrollTo().performTextInput("لاهیجان")
        rule.onNodeWithTag("brief-متراژ").performScrollTo().performTextInput("۵۰۰")
        rule.onNodeWithTag("command-input").performScrollTo().performTextInput("برای زمین لاهیجان یک پست و ریلز بساز")
        rule.onNodeWithTag("voice-command").assertExists().assertIsEnabled()
        rule.onNodeWithTag("run-command").performScrollTo().assertIsEnabled().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("باشه").performClick()
        rule.onNodeWithTag("draft-LISTING").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("share-LISTING").assertIsNotEnabled()
        rule.onNodeWithTag("approve-LISTING").performScrollTo().performClick()
        rule.onNodeWithTag("share-LISTING").assertIsEnabled()
        rule.onNodeWithTag("share-POST").assertIsNotEnabled()
        capture("nima-drafts.png")
        rule.onNodeWithText("History").performClick()
        rule.onNodeWithText("لاهیجان").assertIsDisplayed()
        rule.onNodeWithText("Settings").performClick()
        rule.onNodeWithText("Local templates").assertIsDisplayed()
        rule.onNodeWithText("Workspace").performClick()
        rule.onNodeWithTag("command-input").assertExists()
    }
}
