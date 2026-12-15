package com.mennoxos.stash

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.click
import com.github.takahirom.roborazzi.captureRoboImage
import com.mennoxos.stash.ratings.RKind
import com.mennoxos.stash.ratings.VsLog
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.put
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * End-to-end against a real Stash with the Stash Ratings plugin (skipped unless STASH_URL is set):
 * rates a performer and plays VS matches from the app, then checks that Stash holds exactly what the
 * web plugin reads. Screenshots go to app/build/screens/ratings-*.png.
 *
 *   STASH_URL=http://localhost:9999 ./gradlew :app:testDebugUnitTest --tests '*RatingsLiveTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-night-xxhdpi")
class RatingsLiveTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private val url = System.getenv("STASH_URL")

    private fun settle(ms: Long = 1200) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) {
            Thread.sleep(50)
            ShadowLooper.idleMainLooper()
            rule.mainClock.advanceTimeBy(50)
        }
        rule.waitForIdle()
    }
    private fun waitText(text: String, timeout: Long = 10_000) =
        rule.waitUntil(timeout) { rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    private fun shot(name: String, ms: Long = 1500) { settle(ms); rule.onRoot().captureRoboImage("build/screens/ratings-$name.png") }
    private fun clickText(t: String) { rule.onAllNodesWithText(t).onFirst().performClick(); settle(700) }

    @Test fun rateAndPlayVsAgainstRealStash() {
        assumeTrue("set STASH_URL to run", url != null)
        rule.mainClock.autoAdvance = true
        waitText("Welcome to Stash")
        rule.onNode(hasSetTextAction() and hasText("http://")).performTextReplacement(url!!)
        clickText("Connect")
        waitText("Recently added", 25_000)
        val repo = StashApp.container.ratings
        // start from an unrated performer: a tap on the current value clears it
        runBlocking { repo.set(RKind.Performer, "1", mapOf("face" to null, "body" to null)) }

        // ---- rate a performer from the performer page
        rule.onNode(hasText("Library") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick(); settle(700)
        clickText("Performers")
        waitText("Ava Stone")
        clickText("Ava Stone")
        waitText("Your rating")
        settle(1500)
        rule.onAllNodesWithContentDescription("Rate categories").onFirst().performClick()
        waitText("Face")
        settle(800)
        // tap the 4th of 5 segments on the first two bars: 4 stars = 80
        val bars = rule.onAllNodesWithContentDescription("Rating")
        bars[1].performScrollTo(); settle(600)
        bars[0].performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.75f, height / 2f)) }; settle(1500)
        bars[1].performTouchInput { click(androidx.compose.ui.geometry.Offset(width * 0.95f, height / 2f)) }; settle(1500)
        rule.onAllNodesWithText("Energy").onFirst().performScrollTo()
        shot("01-performer-card")
        val ava = runBlocking { repo.get(RKind.Performer, "1") }
        assertTrue("face saved: ${ava.r.ratings}", ava.r.ratings["face"] == 80.0)
        assertTrue("body saved: ${ava.r.ratings}", ava.r.ratings["body"] == 100.0)
        assertTrue("score written: ${ava.r.score}", ava.r.score == 90.0)
        assertTrue("native rating synced: ${ava.rating100}", ava.rating100 == 90)

        // ---- VS from the card
        rule.onAllNodesWithText("Play VS").onFirst().performScrollTo().performClick(); settle(800)
        waitText("VS")
        settle(2500)
        shot("02-vs-arena")
        runBlocking { repo.savePluginKeys(mapOf("keep_me" to kotlinx.serialization.json.JsonPrimitive("1"))) }
        val before = runBlocking { VsLog.parse(repo.pluginSettings()["vs_log"]).entries.size }
        repeat(3) { i ->
            waitText(if (i == 0) "0 MATCHES" else "$i MATCH")
            settle(900)
            rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, height * (if (i == 1) 0.7f else 0.3f))) }
            waitText(if (i == 0) "1 MATCH" else "${i + 1} MATCHES")
            if (i == 0) shot("03-vs-pick", 300)
            settle(1500)
        }
        runBlocking { repo.flushLog() }
        val log = runBlocking { VsLog.parse(repo.pluginSettings()["vs_log"]) }
        assertTrue("matches logged: ${log.entries.size} vs $before", log.entries.size >= before + 2)
        assertTrue("from the app", log.entries.last { !it.isRun }.src == "app")
        assertTrue("other plugin settings kept", runBlocking { repo.pluginSettings()["keep_me"] } != null)
        runBlocking { repo.savePluginKeys(emptyMap()); val m = repo.pluginSettings() - "keep_me"; StashApp.container.client.query(
            "mutation(\$i: Map!) { configurePlugin(plugin_id: \"stash-ratings\", input: \$i) }",
            kotlinx.serialization.json.buildJsonObject { put("i", kotlinx.serialization.json.JsonObject(m)) }) }

        // ---- winner stays and the hub
        rule.onAllNodesWithText("End").onFirst().performClick(); settle(800)
        clickText("Winner stays")
        shot("04-vs-setup")
        clickText("Start winner stays")
        settle(2500)
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.3f)) }
        settle(2200)
        rule.onRoot().performTouchInput { click(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.3f)) }
        settle(2200)
        shot("05-vs-winner-stays")
        rule.onAllNodesWithContentDescription("Rankings and stats").onFirst().performClick()
        waitText("VS ranking")
        shot("06-hub-ranking", 2500)
        clickText("Stats")
        waitText("RECENT MATCHES")
        shot("07-hub-stats", 2000)
        clickText("Top rated")
        shot("08-hub-top", 2000)
        clickText("Scenes")
        clickText("VS ranking")
        shot("09-hub-scenes", 2000)
    }
}
