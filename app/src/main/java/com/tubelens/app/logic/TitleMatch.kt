package com.tubelens.app.logic

/** Matches a title read off the screen (possibly cut off with "…") to titles from the API. */
object TitleMatch {
    fun clean(title: String): String = title.trim().removeSuffix("…").removeSuffix("...").trim()

    fun score(screenTitle: String, apiTitle: String): Double {
        val a = Seo.normalize(clean(screenTitle))
        val b = Seo.normalize(unescape(apiTitle))
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (a.length >= 12 && b.contains(a)) return 0.95 // truncated on screen
        if (b.length >= 12 && a.contains(b)) return 0.9
        val wa = a.split(' ').toSet()
        val wb = b.split(' ').toSet()
        return wa.intersect(wb).size.toDouble() / wa.union(wb).size
    }

    /** Returns the id of the best-matching (id, title) pair, or null if nothing is close enough. */
    fun best(screenTitle: String, candidates: List<Pair<String, String>>, threshold: Double = 0.75): String? =
        candidates.map { it.first to score(screenTitle, it.second) }
            .filter { it.second >= threshold }
            .maxByOrNull { it.second }
            ?.first

    /** The search endpoint HTML-escapes titles. */
    fun unescape(s: String): String = s
        .replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")
        .replace("&lt;", "<").replace("&gt;", ">")
}
