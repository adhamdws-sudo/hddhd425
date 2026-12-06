package com.example

import android.app.Application
import android.util.Log
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.fcm.NotificationHelper
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

class VideoPlusApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        val firebaseApp = runCatching {
            FirebaseApp.initializeApp(this) ?: FirebaseApp.getApps(this).firstOrNull()
        }.onFailure { err ->
            Log.e(TAG, "FirebaseApp initialization failed", err)
        }.getOrNull()

        if (firebaseApp != null) {
            runCatching {
                val appCheck = FirebaseAppCheck.getInstance(firebaseApp)
                if (BuildConfig.DEBUG) {
                    appCheck.installAppCheckProviderFactory(DebugAppCheckProviderFactory.getInstance())
                } else {
                    appCheck.installAppCheckProviderFactory(PlayIntegrityAppCheckProviderFactory.getInstance())
                }
            }.onFailure { err ->
                Log.w(TAG, "Firebase App Check setup skipped: ${err.message}")
            }
        } else {
            Log.w(TAG, "FirebaseApp is not configured (missing app/google-services.json in build).")
        }

        runCatching {
            NotificationHelper.ensureNotificationChannel(this)
        }.onFailure { err ->
            Log.w(TAG, "Notification channel setup skipped: ${err.message}")
        }
    }

    private companion object {
        const val TAG = "VideoPlusApp"
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(50L * 1024L * 1024L)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}
