package com.mennoxos.stash

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import com.mennoxos.stash.data.HeatMap
import com.mennoxos.stash.data.HeatMath
import com.mennoxos.stash.player.BestPartPill
import com.mennoxos.stash.player.HeatCurve
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the seek bar with heat at rest and while scrubbing, for the PR screenshots. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h300dp-night-xxhdpi")
class HeatBarShotTest {
    @get:Rule val rule = createComposeRule()

    @Test fun heatBar() {
        val dur = 1500.0
        val raw = HeatMath.fromRanges(listOf(0.0 to 1500.0, 0.0 to 400.0) + List(5) { 900.0 to 1010.0 } + List(2) { 300.0 to 360.0 }, dur)
        val s = HeatMath.smooth(raw)
        val heat = HeatMap(HeatMath.normalize(s), dur, HeatMath.peak(s, dur), 8, true)
        rule.setContent {
            Column(Modifier.background(Color(0xFF0B0B0E)).fillMaxWidth().padding(12.dp)) {
                Text("At rest", color = Color.Gray)
                BestPartPill(heat, 200.0, visible = true, onJump = {})
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp, vertical = 22.dp).background(Color(0x33FFFFFF)))
                    HeatCurve(heat, 0.13f, scrubbing = false)
                    Slider(0.13f, {}, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF8C7BFF), inactiveTrackColor = Color.Transparent))
                }
                Box(Modifier.height(20.dp).width(1.dp))
                Text("While scrubbing", color = Color.Gray)
                Box(Modifier.fillMaxWidth()) {
                    Box(Modifier.fillMaxWidth().height(48.dp).padding(horizontal = 10.dp, vertical = 22.dp).background(Color(0x33FFFFFF)))
                    HeatCurve(heat, 0.55f, scrubbing = true)
                    Slider(0.55f, {}, colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color(0xFF8C7BFF), inactiveTrackColor = Color.Transparent))
                }
            }
        }
        rule.mainClock.advanceTimeBy(1000)
        rule.onRoot().captureRoboImage("build/screens/13-heat-bar.png")
    }
}
