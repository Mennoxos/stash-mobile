package com.mennoxos.stash

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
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
        try {
            rule.waitUntil(timeout) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
        } catch (e: Throwable) {
            rule.onRoot().captureRoboImage("build/screens/failed-waiting.png")
            throw AssertionError("Timed out waiting for \"$text\"", e)
        }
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

    private fun organize() {
        // A tag remembered from earlier that was since deleted on the server (Mika's FOREIGN KEY error).
        com.mennoxos.stash.organize.Recents(rule.activity).push(com.mennoxos.stash.organize.Field.Tags, com.mennoxos.stash.data.NameEntry("549", "Old tag"))
        rule.onNodeWithText("Organize").click()
        waitText("to go")
        waitText("in filename")
        shot("12-organize")
        // One tap on a suggestion fills the performer; the card turns ready.
        rule.onAllNodesWithText("Ava Lane").onFirst().click()
        waitText("Ready")
        shot("12b-organize-ready")
        rule.onNodeWithText("Old tag").click()
        settle(300)
        rule.onNodeWithContentDescription("Done").click()
        waitText("no longer in Stash")
        settle(600)
        val saved = mock.mutations.last { it.startsWith("sceneUpdate:") }
        assertTrue(saved, "\"organized\":true" in saved && "performer_ids" in saved && "549" !in saved)
        // The next scene has nobody (a one-shot): it can still be marked done, performer is only recommended.
        waitText("Recommended")
        shot("12c-organize-needs")
        val before = mock.mutations.size
        rule.onNodeWithContentDescription("Done").click()
        settle(800)
        val noPerf = mock.mutations.drop(before).last { it.startsWith("sceneUpdate:") }
        assertTrue(noPerf, "\"organized\":true" in noPerf && "performer_ids" !in noPerf)
        rule.onAllNodesWithText("Search").onFirst().click()
        waitText("Add performers")
        shot("12d-organize-picker")
        rule.onNodeWithText("Done").click()
        settle(800)
        rule.onNodeWithText("Images").click()
        waitText("images to go")
        waitText("Needed")
        shot("12e-organize-images")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(800)
    }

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

        // Mid-way through opening a scene: the card's picture is flying up into the player.
        rule.mainClock.autoAdvance = false
        rule.onAllNodesWithText("Signal Test").onFirst().performClick()
        rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeBy(150)
        rule.onRoot().captureRoboImage("build/screens/04a-scene-open-mid.png")
        rule.mainClock.autoAdvance = true
        settle(800)
        waitText("Markers")
        waitText("Best part")
        rule.onRoot().captureRoboImage("build/screens/04d-heat-bar.png")
        shot("04-scene")
        // Queue it from the scene page (the action row scrolls sideways).
        rule.onNodeWithText("Queue").performScrollTo().performClick(); settle(400)
        waitText("Queued")
        assertTrue(StashApp.container.queue.ids.value == listOf("1"))
        rule.onNodeWithText("Edit").performScrollTo()
        rule.onNodeWithText("Edit").click()
        waitText("Edit scene")
        waitText("Search")
        shot("04c-edit-sheet")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle(800)
        // Mid back-gesture: the page shrinks into a card over the list underneath.
        val back = rule.activity.onBackPressedDispatcher
        rule.runOnUiThread {
            back.dispatchOnBackStarted(androidx.activity.BackEventCompat(0f, 1200f, 0f, androidx.activity.BackEventCompat.EDGE_LEFT))
        }
        for (i in 1..9) {
            rule.runOnUiThread { back.dispatchOnBackProgressed(androidx.activity.BackEventCompat(i * 35f, 1200f, i * 0.05f, androidx.activity.BackEventCompat.EDGE_LEFT)) }
            settle(60)
        }
        settle(300)
        rule.onRoot().captureRoboImage("build/screens/04b-back-gesture.png")
        rule.runOnUiThread { back.onBackPressed() }
        settle(800)
        waitText("Signal Test")

        tab("Gallery")
        waitText("Beach day")
        shot("03b-gallery")
        rule.onNodeWithText("Images").click()
        shot("03c-gallery-images")
        rule.onNodeWithText("Galleries").click()

        tab("Shorts")
        settle(2000)
        shot("05-shorts")
        rule.onNodeWithContentDescription("Change feed").click()
        waitText("What to watch")
        shot("05b-shorts-feeds")
        rule.onNodeWithText("Vertical").click()
        settle(600)
        assertTrue(StashApp.container.settings.value.shortsSource == "portrait")

        StashApp.container.redgifs.baseUrl = mock.baseUrl + "/rg"
        rule.onNodeWithText("RedGifs").click()
        waitText("@sunsetclips")
        shot("06-redgifs")
        rule.onNodeWithContentDescription("Change feed").click()
        waitText("What to watch")
        shot("06d-redgifs-feeds")
        rule.onNodeWithText("Top week").click()
        settle(600)
        assertTrue(StashApp.container.settings.value.redgifsFeed == "top7")
        rule.onNodeWithContentDescription("Search RedGifs").click()
        shot("06b-redgifs-search")
        rule.onNodeWithText("Cancel").click()
        rule.onAllNodesWithText("@sunsetclips").onFirst().click()
        waitText("Follow")
        shot("06c-redgifs-creator")
        assertTrue(mock.redgifsCalls.any { it.startsWith("/v2/users/sunsetclips/search") })
        rule.onNodeWithText("Follow").click()
        waitText("Following")
        assertTrue(StashApp.container.settings.value.redgifsFollowing == "sunsetclips")
        // Back to Stash returns to the last Stash feed.
        rule.onNodeWithText("Stash").click()
        assertTrue(StashApp.container.settings.value.shortsSource == "portrait")

        tab("Library")
        shot("07-library")
        organize()
        tab("Library")
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Insights")); settle(400)
        rule.onNodeWithText("Up next").click()
        waitText("Play all")
        shot("13-queue")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(800)
        rule.onNodeWithText("Insights").click()
        waitText("TIME WATCHED")
        waitText("Most watched performers")
        shot("14-insights")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle(800)
        rule.onNode(hasScrollAction()).performScrollToNode(hasText("Your library")); settle(400)
        // Mid-way through opening a menu tile: the tile grows into the page, the menu sinks back.
        rule.mainClock.autoAdvance = false
        rule.onNodeWithText("Performers").performClick()
        rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeBy(160)
        rule.onRoot().captureRoboImage("build/screens/07c-menu-open-mid.png")
        rule.mainClock.autoAdvance = true
        settle(800)
        waitText("Ava Lane")
        shot("08-performers")
        rule.runOnUiThread {
            back.dispatchOnBackStarted(androidx.activity.BackEventCompat(0f, 1200f, 0f, androidx.activity.BackEventCompat.EDGE_LEFT))
        }
        for (i in 1..9) {
            rule.runOnUiThread { back.dispatchOnBackProgressed(androidx.activity.BackEventCompat(i * 35f, 1200f, i * 0.05f, androidx.activity.BackEventCompat.EDGE_LEFT)) }
            settle(60)
        }
        settle(300)
        rule.onRoot().captureRoboImage("build/screens/08b-menu-back-gesture.png")
        rule.runOnUiThread { back.dispatchOnBackCancelled() }
        settle(800)
        rule.onAllNodesWithText("Ava Lane").onFirst().click()
        waitText("Shorts")
        shot("09-performer")
        rule.activity.onBackPressedDispatcher.onBackPressed(); settle(400)
        rule.activity.onBackPressedDispatcher.onBackPressed()
        // Coming back to Library: the overview is there on the first frame (cached), not loaded late.
        rule.mainClock.autoAdvance = false
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        assertTrue(rule.onAllNodesWithText("Your library").fetchSemanticsNodes().isNotEmpty())
        assertTrue(rule.onAllNodesWithText("Counting", substring = true).fetchSemanticsNodes().isEmpty())
        rule.mainClock.autoAdvance = true
        settle(600)
        shot("07b-library-return")

        tab("Home")
        rule.onNodeWithContentDescription("Settings").click()
        waitText("Background")
        shot("11-settings")
        // Two quick taps on the back arrow of a page one level deep: lands on Home, never on a blank screen.
        // (The leaving page drops out of the semantics tree, so the second tap calls the same click action.)
        val tapBack = rule.onNodeWithContentDescription("Back").fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        rule.runOnUiThread { tapBack(); tapBack() }
        settle(1000)
        waitText("1 queued")
        shot("02b-home-queue")

        assertTrue(mock.queries.any { "findScenes" in it })
    }
}
