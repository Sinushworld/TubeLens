package com.tubelens.app.data

import android.content.Context
import com.tubelens.app.logic.Seo
import com.tubelens.app.logic.TitleMatch

/**
 * Remembers which video ID belongs to a title + channel, and which channel ID belongs to a
 * channel name or handle, so finding the same video or channel again costs nothing.
 */
class Lookups(context: Context) {
    private val sp = context.getSharedPreferences("lookups", Context.MODE_PRIVATE)

    private fun videoKey(title: String, owner: String?) =
        "v:" + Seo.normalize(TitleMatch.clean(title)) + "|" + Seo.normalize(owner.orEmpty())

    fun video(title: String, owner: String?): String? = sp.getString(videoKey(title, owner), null)
    fun putVideo(title: String, owner: String?, id: String) = put(videoKey(title, owner), id)

    fun channelByName(name: String): String? = sp.getString("c:" + Seo.normalize(name), null)
    fun putChannelByName(name: String, id: String) = put("c:" + Seo.normalize(name), id)

    fun channelByHandle(handle: String): String? = sp.getString("h:" + handle.removePrefix("@").lowercase(), null)
    fun putChannelByHandle(handle: String, id: String) = put("h:" + handle.removePrefix("@").lowercase(), id)

    fun clear() = sp.edit().clear().apply()

    private fun put(key: String, value: String) {
        if (sp.all.size > 2000) sp.edit().clear().apply()
        sp.edit().putString(key, value).apply()
    }
}
