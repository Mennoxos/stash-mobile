package com.mennoxos.stash

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.AfterClass
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * Drives the real app against [MockStash]: logs in, opens each main screen and saves a screenshot
 * to app/build/screens/. Fails if a screen crashes or a GraphQL query can't be parsed.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ScreensTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    companion object {
        val mock = MockStash()
        @BeforeClass @JvmStatic fun up() = mock.start()
        @AfterClass @JvmStatic fun down() = mock.server.shutdown()
    }

    private fun settle(ms: Long = 1500) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            Thread.sleep(50)
            ShadowLooper.idleMainLooper()
            rule.mainClock.advanceTimeBy(50)
        }
        rule.waitForIdle()
    }

    private fun waitText(text: String, timeout: Long = 8000) {
        rule.waitUntil(timeout) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun shot(name: String) {
        settle()
        rule.onRoot().captureRoboImage("build/screens/$name.png")
    }

    private fun tab(name: String) {
        rule.onNode(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        settle(600)
    }

    private fun SemanticsNodeInteraction.click() = performClick().also { settle(600) }

    @Test fun walkThroughScreens() {
        rule.mainClock.autoAdvance = true
        waitText("Welcome to Stash")
        shot("01-login")
        rule.onNode(hasSetTextAction() and hasText("http://")).performTextReplacement(mock.baseUrl)
        rule.onNodeWithText("Connect").click()
        waitText("Recently added")
        shot("02-home")

        tab("Scenes")
        waitText("Signal Test")
        shot("03-scenes")

        rule.onAllNodesWithText("Signal Test").onFirst().click()
        waitText("Markers")
        shot("04-scene")
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle(600)

        tab("Shorts")
        settle(2000)
        shot("05-shorts")

        StashApp.container.redgifs.baseUrl = mock.baseUrl + "/rg"
        // The RedGifs chip sits off-screen at the end of the source row; pick it the way the chip does.
        kotlinx.coroutines.runBlocking { StashApp.container.prefs.update { it.copy(shortsSource = "redgifs") } }
        settle(600)
        waitText("@sunsetclips")
        shot("06-redgifs")
        rule.onNodeWithContentDescription("Search RedGifs").click()
        shot("06b-redgifs-search")
        rule.onNodeWithText("Cancel").click()
        rule.onAllNodesWithText("@sunsetclips").onFirst().click()
        waitText("+ Follow")
        shot("06c-redgifs-creator")
        assertTrue(mock.redgifsCalls.any { it.startsWith("/v2/users/sunsetclips/search") })
        rule.onNodeWithText("+ Follow").click()
        waitText("Following 1")
        kotlinx.coroutines.runBlocking { StashApp.container.prefs.update { it.copy(shortsSource = "short") } }
        settle(600)

        tab("Library")
        shot("07-library")
        rule.onNodeWithText("Performers").click()
        waitText("Ava Lane")
        shot("08-performers")
        rule.onAllNodesWithText("Ava Lane").onFirst().click()
        waitText("Shorts")
        shot("09-performer")
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle(400)
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle(400)

        tab("Home")
        rule.onNodeWithContentDescription("Settings").click()
        waitText("Background")
        shot("11-settings")

        assertTrue(mock.queries.any { "findScenes" in it })
    }
}
