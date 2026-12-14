package com.tubelens.app

import android.app.Application
import com.tubelens.app.data.ApiCache
import com.tubelens.app.data.Repo
import com.tubelens.app.data.YouTubeApi

class TubeLensApp : Application() {
    override fun onCreate() {
        super.onCreate()
        cache = ApiCache(this)
        repo = Repo(YouTubeApi(this, cache), this)
    }

    companion object {
        lateinit var repo: Repo
            private set
        lateinit var cache: ApiCache
            private set
    }
}
