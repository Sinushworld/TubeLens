# TubeLens: vidIQ-style YouTube insights for Android

Android doesn't let apps inject into the YouTube app the way Chrome extensions inject into youtube.com.
TubeLens gets as close as Android allows: in the YouTube app tap **Share → Analyze with TubeLens**
and the report slides up over YouTube. Swipe back and you're still in your video.

## Features

| | |
|---|---|
| **Video scorecard** | Views, views/hour, likes, comments, engagement rate, outlier score (vs the channel's typical video), estimated earnings |
| **SEO score** | 12-point checklist scored out of 100 for any target keyword: title, description, chapters, tags, hashtags, captions, HD |
| **Tags** | The video's hidden tags with one-tap copy; tap any tag to research it |
| **Channel report** | Subscribers, total views, typical views, views ÷ subs, upload rate, last-30-day views, monthly earnings estimate, channel keywords, recent uploads with outlier badges |
| **Keyword research** | Live YouTube autocomplete (free), plus a competition analysis of the top 10 results: keyword score, demand, competition, tags the top videos share, more keyword ideas |
| **Trending** | Most popular videos in your country, by category, with views/hour |

Also works from the text-selection menu: select a link or a phrase anywhere → **Analyze with TubeLens**.

## The bubble (optional)

Turn it on in **Settings → Bubble inside YouTube**. A small button then floats over every video you watch
in the YouTube app, showing views per hour read straight off the screen (no API call). Tap it for the full report.
Drag to move; long-press or drag to the bottom to hide it for that video.

How it works: an Accessibility service limited to the YouTube app reads the title, channel, views and upload age
from the screen, on the phone. The bubble is an accessibility overlay, so no "draw over apps" permission is needed.

- **Installed from a file?** Android 13+ greys out the switch. Open App info → ⋮ → *Allow restricted settings*.
- **Works with YouTube in English.** YouTube redesigns its screens now and then. If the bubble stops appearing,
  use Settings → *Copy last YouTube screen read* and update the rules in `logic/ScreenReader.kt`.
- **Publishing on Google Play:** apps using Accessibility for non-disability features must show the in-app consent
  screen (included), fill in the Accessibility declaration in Play Console, and submit a short video of the feature.
  Expect a manual review.

## Saving API units

| Feature | How it saves |
|---|---|
| On-phone cache | Reports are saved: videos 30 min, channels 12 h, uploads 2 h, keyword searches 24 h. Repeat opens cost 0. |
| Stale fallback | If the quota runs out or you're offline, the last saved copy is shown instead of an error. |
| Bubble lookups | Video ID found from memory (0), the channel's latest 50 uploads (1–2), and only then a 100-unit search. |
| Free lookups (opt-in) | Uses youtube.com's search page instead of the 100-unit API search. Keyword analysis drops from ~102 to ~2 units. Unofficial and against YouTube's terms: fine for personal use, leave it off in anything you publish. |
| Usage meter | Settings shows units used and saved today. |

Need more than 10,000 units a day? Google lets you request a higher quota for free through the
YouTube API quota extension form in Google Cloud Console.

## 1. Get a free YouTube API key (2 minutes)

1. Go to <https://console.cloud.google.com/apis/library/youtube.googleapis.com> and sign in.
2. Create a project (any name), then tap **Enable** on *YouTube Data API v3*.
3. **APIs & Services → Credentials → Create credentials → API key**. Copy it.
4. Open TubeLens → **Settings**, paste the key, tap **Save & test**.

Free keys get 10,000 units/day: a video report costs ~4, a channel report ~3, trending 1,
a keyword competition analysis ~102. Autocomplete is free.

## 2. Build the APK

### Option A: no computer needed (GitHub builds it for you)

1. Create a new repository on GitHub and upload everything in this folder (keep the `.github` folder).
2. Open the **Actions** tab. The *Build APK* workflow runs on every push (or tap **Run workflow**).
3. When it finishes (~5 min), open the run and download **TubeLens-apk**.
4. Unzip it on your phone and install `app-release.apk` (allow "Install unknown apps" when asked).

### Option B: Android Studio

Open this folder in Android Studio (Ladybug or newer), let Gradle sync, then **Run ▶** on your phone,
or **Build → Build APK(s)**. From a terminal: `./gradlew assembleRelease`.

## Project layout

```
app/src/main/java/com/tubelens/app/
  MainActivity.kt        tabs: Analyze · Keywords · Trending · Settings
  ShareActivity.kt       the overlay sheet opened from YouTube's Share menu
  data/YouTubeApi.kt     YouTube Data API v3 + autocomplete client
  data/Repo.kt           combines calls into reports
  data/YtLinks.kt        parses youtu.be, /watch, /shorts, /live, /@handle, /channel links
  data/ApiCache.kt       on-phone response cache
  data/Lookups.kt        remembers title → video ID and name → channel ID
  data/Quota.kt          daily usage meter
  bubble/                Accessibility service + floating bubble
  logic/ScreenReader.kt  reads title/channel/views from YouTube's screen
  logic/TitleMatch.kt    matches screen titles (even cut off with …) to real videos
  logic/Seo.kt           SEO checklist and scoring
  logic/Metrics.kt       views/hour, engagement, outlier score, earnings
  logic/KeywordScore.kt  keyword opportunity score
  ui/                    Jetpack Compose screens
app/src/test/            unit tests for links, scoring and formatting
```

Tech: Kotlin 2.1, Jetpack Compose (Material 3), coroutines, Coil. Min Android 8.0.

## Notes

- Keyword "demand" and "competition" are estimates from the current top results. YouTube doesn't publish search volume.
- Earnings use the RPM range in Settings (default $0.50–$3.00 per 1,000 views). Real RPM varies widely.
- The release APK is signed with a debug key so it installs directly. Use your own keystore before publishing to the Play Store.
- Not affiliated with YouTube, Google or vidIQ.
