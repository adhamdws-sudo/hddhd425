package com.example.fcm

import android.util.Log
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class VideoPlusMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(TAG, "Refreshed FCM token")
        val uid = Firebase.auth.currentUser?.uid ?: return
        val dbId = applicationContext.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
            .collection("users")
            .document(uid)
            .collection("private")
            .document("info")
            .update(
                mapOf(
                    "fcmToken" to token,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            .addOnFailureListener { err ->
                Log.w(TAG, "Could not sync FCM token yet: ${err.message}")
            }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val title = message.notification?.title ?: message.data["title"] ?: getString(R.string.app_name)
        val body = message.notification?.body ?: message.data["body"] ?: return
        val targetVideoId = message.data["videoId"]
        NotificationHelper.showBrandedNotification(
            context = this,
            title = title,
            body = body,
            targetVideoId = targetVideoId,
        )
    }

    companion object {
        private const val TAG = "VideoPlusFCM"
        const val EXTRA_VIDEO_ID = "extra_video_id"
    }
}
