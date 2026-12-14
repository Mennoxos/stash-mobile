package com.mennoxos.stash

import com.mennoxos.stash.data.ListQuery
import com.mennoxos.stash.data.Scope
import com.mennoxos.stash.data.StashClient
import com.mennoxos.stash.player.Sprites
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpritesAndFiltersTest {
    @Test fun parsesStashVtt() {
        val vtt = """
            WEBVTT

            00:00:00.000 --> 00:00:05.000
            abc_sprite.jpg#xywh=0,0,160,90

            00:00:05.000 --> 00:00:10.000
            abc_sprite.jpg#xywh=160,0,160,90
        """.trimIndent()
        val sheet = Sprites.parse(vtt, "http://s:9999/scene/1/vtt/thumbs", null)
        assertNotNull(sheet)
        assertEquals("http://s:9999/scene/1/vtt/abc_sprite.jpg", sheet!!.imageUrl)
        assertEquals(160, sheet.at(7.0)!!.x)
    }

    @Test fun sceneFilterForPerformerScopeAndShortClips() {
        val q = ListQuery(scope = Scope("performer", "12"), maxMinutes = 3, orientation = "PORTRAIT")
        val f = q.sceneFilter()
        assertEquals("12", f["performers"]!!.jsonObject["value"].toString().trim('[', ']', '"'))
        assertEquals("LESS_THAN", f["duration"]!!.jsonObject["modifier"]!!.jsonPrimitive.content)
        assertEquals("181", f["duration"]!!.jsonObject["value"]!!.jsonPrimitive.content)
        assertTrue(f.containsKey("orientation"))
        assertFalse(f.containsKey("tags"))
    }

    @Test fun normalizesServerUrl() {
        assertEquals("http://192.168.1.5:9999", StashClient.normalizeUrl(" 192.168.1.5:9999/ "))
        assertEquals("https://stash.example.com", StashClient.normalizeUrl("https://stash.example.com/graphql"))
    }

    @Test fun resolvesSocialLocalhostUrls() {
        val c = StashClient()
        c.configure(com.mennoxos.stash.data.ServerConfig("http://10.0.0.2:9999", ""))
        assertEquals("http://10.0.0.2:9999/scene/3/screenshot", c.resolve("http://localhost:9999/scene/3/screenshot"))
        assertEquals("http://10.0.0.2:9999/performer/4/image", c.resolve("/performer/4/image"))
        assertEquals("https://cdn.example.com/x.jpg", c.resolve("https://cdn.example.com/x.jpg"))
    }
}
