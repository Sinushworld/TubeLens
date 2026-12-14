package com.tubelens.app

import com.tubelens.app.logic.ScreenNode
import com.tubelens.app.logic.ScreenReader
import com.tubelens.app.logic.TitleMatch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenReaderTest {

    @Test fun readsTheWatchPage() {
        val nodes = listOf(
            ScreenNode("Search", top = 40),
            ScreenNode("12:45", top = 500),
            ScreenNode("How I edit videos on my phone", top = 700),
            ScreenNode("1.2M views  3d ago  #editing  ...more", top = 760),
            ScreenNode("Ali Abdaal", top = 830),
            ScreenNode("4.9M subscribers", top = 850),
            ScreenNode("Subscribe", top = 830),
            ScreenNode("Like", top = 900),
            ScreenNode("Another video I made · 2 views · 1 year ago", top = 1500),
        )
        val v = ScreenReader.parse(nodes)!!
        assertEquals("How I edit videos on my phone", v.title)
        assertEquals("Ali Abdaal", v.channel)
        assertEquals(1_200_000L, v.views)
        assertEquals(72.0, v.ageHours!!, 0.01)
        assertEquals(16_666.0, v.viewsPerHour!!, 1.0)
    }

    @Test fun readsChannelFromCombinedTextAndNewLayoutWithoutSubscriberWord() {
        val combined = listOf(
            ScreenNode("iPhone 17 review: worth it?…", top = 700),
            ScreenNode("356K views 5 hours ago", top = 760),
            ScreenNode("Marques Brownlee 19.7M subscribers", top = 830),
        )
        val v = ScreenReader.parse(combined)!!
        assertEquals("iPhone 17 review: worth it?", v.title)
        assertEquals("Marques Brownlee", v.channel)
        assertEquals(5.0, v.ageHours!!, 0.01)

        val newLayout = listOf(
            ScreenNode("Budget phones under 15000", top = 700),
            ScreenNode("88K views", top = 760),
            ScreenNode("2 weeks ago", top = 760),
            ScreenNode("Technical Guruji", top = 830),
            ScreenNode("23M", top = 830),
            ScreenNode("Subscribe", top = 830),
        )
        val w = ScreenReader.parse(newLayout)!!
        assertEquals("Budget phones under 15000", w.title)
        assertEquals("Technical Guruji", w.channel)
        assertEquals(88_000L, w.views)
        assertEquals(24 * 14.0, w.ageHours!!, 0.01)
    }

    @Test fun readsShorts() {
        val nodes = listOf(
            ScreenNode("Shorts", top = 40),
            ScreenNode("@techburner", top = 1700),
            ScreenNode("Subscribe", top = 1700),
            ScreenNode("This phone costs ₹999 #shorts", top = 1760),
        )
        val v = ScreenReader.parse(nodes)!!
        assertTrue(v.isShort)
        assertEquals("techburner", v.handle)
        assertEquals("This phone costs ₹999 #shorts", v.title)
        assertNull(v.views)
    }

    @Test fun ignoresTheHomeFeed() {
        val nodes = listOf(
            ScreenNode("Home", top = 2200),
            ScreenNode("Some video title - 12 minutes - Go to channel - Chan - 1.2M views - 2 days ago - play video", top = 300),
            ScreenNode("Another one - 3 minutes - Go to channel - Other - 5K views - 1 hour ago - play video", top = 900),
        )
        assertNull(ScreenReader.parse(nodes))
    }

    @Test fun parsesCountsAndAges() {
        assertEquals(1_200_000L, ScreenReader.parseCount("1.2M"))
        assertEquals(1_234_567L, ScreenReader.parseCount("1,234,567"))
        assertEquals(350_000L, ScreenReader.parseCount("3.5 lakh"))
        assertEquals(0L, ScreenReader.parseCount("No"))
        assertEquals(1 / 60.0 * 5, ScreenReader.ageHours("5 minutes ago")!!, 0.001)
        assertEquals(24 * 30.0 * 2, ScreenReader.ageHours("2mo ago")!!, 0.001)
        assertEquals(24 * 365.0, ScreenReader.ageHours("Streamed 1 year ago")!!, 0.001)
    }

    @Test fun matchesTruncatedTitles() {
        val uploads = listOf(
            "a1" to "My morning routine (2026)",
            "b2" to "iPhone 17 review: worth it? After 2 weeks",
            "c3" to "Q&amp;A with you",
        )
        assertEquals("b2", TitleMatch.best("iPhone 17 review: worth it?…", uploads))
        assertEquals("c3", TitleMatch.best("Q&A with you", uploads))
        assertNull(TitleMatch.best("Completely different video", uploads))
    }
}
