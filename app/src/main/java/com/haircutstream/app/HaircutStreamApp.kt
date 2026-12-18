package com.haircutstream.app

import android.app.Application
import com.haircutstream.app.data.auth.GoogleAuthManager
import com.haircutstream.app.data.drive.GoogleDriveService
import com.haircutstream.app.data.prefs.AppPreferences
import com.haircutstream.app.data.repository.VideoRepository
import com.haircutstream.app.data.youtube.YouTubeThumbnailService
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class HaircutStreamApp : Application() {

    lateinit var httpClient: OkHttpClient
        private set
    lateinit var authManager: GoogleAuthManager
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var repository: VideoRepository
        private set

    override fun onCreate() {
        super.onCreate()
        httpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
        authManager = GoogleAuthManager(this)
        preferences = AppPreferences(this)
        val driveService = GoogleDriveService(httpClient, authManager)
        val youtubeService = YouTubeThumbnailService(httpClient, preferences)
        repository = VideoRepository(preferences, driveService, youtubeService)
    }
}
