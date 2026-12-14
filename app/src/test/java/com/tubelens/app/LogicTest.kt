package com.tubelens.app

import com.tubelens.app.data.ChannelRef
import com.tubelens.app.data.Target
import com.tubelens.app.data.Video
import com.tubelens.app.data.YtLinks
import com.tubelens.app.logic.Fmt
import com.tubelens.app.logic.KeywordScore
import com.tubelens.app.logic.Metrics
import com.tubelens.app.logic.Seo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

class LogicTest {

    private val now = Instant.parse("2026-12-13T12:00:00Z")

    private fun video(
        id: String = "abcdefghijk",
        title: String = "How to edit videos on Android",
        description: String = "",
        tags: List<String> = emptyList(),
        views: Long = 1000,
        daysAgo: Long = 10,
        captions: Boolean = false,
        hd: Boolean = true,
    ) = Video(
        id = id, title = title, description = description, channelId = "UC1", channelTitle = "Chan",
        publishedAt = now.minus(Duration.ofDays(daysAgo)), tags = tags, categoryId = "27",
        thumbnailUrl = null, durationSec = 600, views = views, likes = 50, comments = 10,
        hasCaptions = captions, isHd = hd, liveStatus = "none", language = null,
    )

    // ---------------------------------------------------------------- links

    @Test fun parsesShareLinksFromTheYouTubeApp() {
        assertEquals(Target.VideoTarget("dQw4w9WgXcQ"), YtLinks.parse("https://youtu.be/dQw4w9WgXcQ?si=AbC123"))
        assertEquals(Target.VideoTarget("dQw4w9WgXcQ"), YtLinks.parse("Check this out https://youtu.be/dQw4w9WgXcQ"))
        assertEquals(Target.VideoTarget("dQw4w9WgXcQ"), YtLinks.parse("https://m.youtube.com/watch?v=dQw4w9WgXcQ&t=42s"))
        assertEquals(Target.VideoTarget("aBcD_123-xy"), YtLinks.parse("https://youtube.com/shorts/aBcD_123-xy?feature=share"))
        assertEquals(Target.VideoTarget("aBcD_123-xy"), YtLinks.parse("https://www.youtube.com/live/aBcD_123-xy"))
        assertEquals(Target.VideoTarget("dQw4w9WgXcQ"), YtLinks.parse("youtu.be/dQw4w9WgXcQ"))
    }

    @Test fun parsesChannelLinks() {
        assertEquals(Target.ChannelTarget(ChannelRef.Handle("mkbhd")), YtLinks.parse("https://youtube.com/@mkbhd?si=x"))
        assertEquals(
            Target.ChannelTarget(ChannelRef.Id("UCBJycsmduvYEL83R_U4JriQ")),
            YtLinks.parse("https://www.youtube.com/channel/UCBJycsmduvYEL83R_U4JriQ"),
        )
        assertEquals(Target.ChannelTarget(ChannelRef.Handle("tseries")), YtLinks.parse("@tseries"))
        assertEquals(Target.ChannelTarget(ChannelRef.Username("google")), YtLinks.parse("https://youtube.com/user/google"))
    }

    @Test fun plainTextBecomesKeywordAndOtherLinksAreRejected() {
        assertEquals(Target.KeywordTarget("programming"), YtLinks.parse("programming"))
        assertEquals(Target.KeywordTarget("Programming"), YtLinks.parse("Programming"))
        assertEquals(Target.KeywordTarget("budget phone review"), YtLinks.parse("budget phone review"))
        assertEquals(Target.VideoTarget("dQw4w9WgXcQ"), YtLinks.parse("dQw4w9WgXcQ"))
        assertNull(YtLinks.parse("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(YtLinks.parse("   "))
    }

    // --------------------------------------------------------------- format

    @Test fun formatsNumbers() {
        assertEquals("999", Fmt.compact(999))
        assertEquals("1.2K", Fmt.compact(1234))
        assertEquals("12M", Fmt.compact(12_000_000))
        assertEquals("1.5B", Fmt.compact(1_500_000_000))
        assertEquals("120K", Fmt.compact(120_400))
        assertEquals("4.5", Fmt.num(4.5))
        assertEquals("3", Fmt.num(3.0))
        assertEquals("1:02:03", Fmt.duration(3723))
        assertEquals("9:05", Fmt.duration(545))
        assertEquals("2.3x", Fmt.multiple(2.345))
        assertEquals("3d ago", Fmt.age(now.minus(Duration.ofDays(3)), now))
    }

    // -------------------------------------------------------------- metrics

    @Test fun outlierUsesMedianOfOlderUploads() {
        val recent = listOf(
            video(id = "a0000000001", views = 1000, daysAgo = 5),
            video(id = "a0000000002", views = 2000, daysAgo = 12),
            video(id = "a0000000003", views = 3000, daysAgo = 20),
            video(id = "a0000000004", views = 999_999, daysAgo = 0), // too new to count
        )
        val target = video(id = "zzzzzzzzzzz", views = 8000)
        val baseline = Metrics.baseline(recent, target.id, now)
        assertEquals(2000.0, baseline!!, 0.001)
        assertEquals(4.0, Metrics.outlier(target, baseline)!!, 0.001)
        assertNull(Metrics.baseline(recent.take(2), null, now))
    }

    @Test fun engagementAndEarnings() {
        val v = video(views = 1000) // 50 likes + 10 comments
        assertEquals(6.0, Metrics.engagementRate(v)!!, 0.001)
        val (low, high) = Metrics.earnings(100_000, 0.5, 3.0)
        assertEquals(50.0, low, 0.001)
        assertEquals(300.0, high, 0.001)
    }

    // ------------------------------------------------------------------ SEO

    @Test fun seoRewardsAWellOptimisedVideo() {
        val good = video(
            title = "How to edit videos on Android: complete beginner guide",
            description = "Learn how to edit videos on Android with free apps. " + "x".repeat(300) +
                "\n0:00 Intro\n1:20 Apps\n4:05 Exporting\n#android #videoediting",
            tags = listOf("edit videos on android", "android video editor", "video editing app", "capcut tutorial",
                "how to edit videos", "kinemaster", "mobile editing", "beginner video editing", "free video editor",
                "inshot tutorial"),
            captions = true,
        )
        val result = Seo.analyze(good, "edit videos on android")
        assertTrue("score was ${result.score}: ${result.checks.filter { !it.passed }}", result.score >= 90)
        assertTrue(Seo.hasChapters(good.description))
        assertEquals(2, Seo.hashtags(good).size)
    }

    @Test fun seoFlagsAPoorlyOptimisedVideo() {
        val bad = video(title = "vlog", description = "", tags = emptyList(), hd = false)
        val result = Seo.analyze(bad, "travel vlog india")
        assertTrue("score was ${result.score}", result.score <= 10)
        assertEquals(100, result.checks.sumOf { it.weight })
    }

    @Test fun keywordMatchingAndDefaults() {
        assertEquals(Seo.Match.Exact, Seo.match("Best Budget Phones (2026)!", "budget phones"))
        assertEquals(Seo.Match.AllWords, Seo.match("Phones on a budget", "budget phones"))
        assertEquals(Seo.Match.None, Seo.match("Laptop review", "budget phones"))
        assertEquals("first tag", Seo.defaultKeyword(video(tags = listOf(" first tag ", "second"))))
        assertEquals("edit videos android", Seo.defaultKeyword(video(title = "How to edit videos on Android")))
        assertEquals(listOf("tech", "phone reviews", "india"), Seo.splitKeywords("tech \"phone reviews\" india"))
    }

    // -------------------------------------------------------------- keyword

    @Test fun keywordScoreIsBoundedAndCountsTags() {
        val vids = (1..10).map {
            video(id = "v%010d".format(it), title = "budget phones $it", views = 50_000L * it,
                daysAgo = 30L * it, tags = listOf("budget phones", "tech"))
        }
        val r = KeywordScore.build("budget phones", vids, emptyList(), now = now)
        assertTrue(r.score in 0..100)
        assertEquals(10, r.exactTitleMatches)
        assertEquals(6, r.freshCount) // 30..180 days old
        assertEquals("budget phones" to 10, r.topTags.first())
        assertEquals(0, KeywordScore.build("x", emptyList(), emptyList(), now = now).score)
    }
}
