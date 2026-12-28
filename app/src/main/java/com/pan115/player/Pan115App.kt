package com.pan115.player

import android.app.Application
import android.content.Context
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.pan115.player.core.network.ApiRateLimiter
import com.pan115.player.data.local.CoverCacheManager
import com.pan115.player.data.local.Pan115Database
import com.pan115.player.data.local.SessionStore
import com.pan115.player.data.model.Pan115Constants
import com.pan115.player.data.remote.Pan115ApiClient
import com.pan115.player.data.repository.Pan115Repository
import com.pan115.player.data.update.ApkInstaller
import com.pan115.player.data.update.AppUpdateService
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AppContainer(context: Context) {

    val sessionStore: SessionStore = SessionStore(context)

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(35, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val mediaOkHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val database: Pan115Database = Pan115Database.create(context)
    val coverCacheManager: CoverCacheManager = CoverCacheManager(context, okHttpClient)

    val apiClient: Pan115ApiClient = Pan115ApiClient(
        okHttpClient = okHttpClient,
        credentialProvider = { sessionStore.currentCredential() },
        rateLimiter = ApiRateLimiter(minIntervalMs = 400L)
    )

    val repository: Pan115Repository = Pan115Repository(
        api = apiClient,
        sessionStore = sessionStore,
        database = database,
        coverCache = coverCacheManager
    )

    val appUpdateService: AppUpdateService = AppUpdateService(okHttpClient = okHttpClient)
    val updatesDirectoryProvider: () -> java.io.File = { ApkInstaller.updatesDirectory(context) }

    fun createCoverImageLoader(context: Context): ImageLoader {
        val coverHttpClient = okHttpClient.newBuilder()
            .addInterceptor { chain ->
                val cred = sessionStore.currentCredential()
                val req = chain.request().newBuilder()
                    .header("User-Agent", cred.userAgent.ifBlank { Pan115Constants.DEFAULT_USER_AGENT })
                    .apply {
                        val cookie = cred.toCookieHeader()
                        if (cookie.isNotBlank()) header("Cookie", cookie)
                    }
                    .header("Referer", Pan115Constants.REFERER_115)
                    .build()
                chain.proceed(req)
            }
            .build()

        return ImageLoader.Builder(context)
            .okHttpClient(coverHttpClient)
            .crossfade(true)
            .build()
    }
}

class Pan115App : Application(), ImageLoaderFactory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(): ImageLoader = container.createCoverImageLoader(this)
}
