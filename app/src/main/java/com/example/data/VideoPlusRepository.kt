package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.example.R
import android.util.Patterns
import com.example.model.AdminAnnouncement
import com.example.model.AppCloudConfig
import com.example.model.AppNotification
import com.example.model.ChatMessage
import com.example.model.ChatThread
import com.example.model.MonetizationConfig
import com.example.model.NotificationType
import com.example.model.PayoutRequest
import com.example.model.PhotoPost
import com.example.model.PhotoPostComment
import com.example.model.PlaybackQualityMode
import com.example.model.PrivateAccountInfo
import com.example.model.PublicProfile
import com.example.model.RewardWallet
import com.example.model.SavedVideoRef
import com.example.model.Subscription
import com.example.model.ThemeModePreference
import com.example.model.VideoCategory
import com.example.model.VideoComment
import com.example.model.VideoItem
import com.example.model.VideoPrivacy
import com.example.model.VideoReport
import com.example.model.VideoVote
import com.example.model.VoteType
import com.example.model.WatchHistoryItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
import com.google.firebase.storage.StorageMetadata
import com.google.firebase.storage.UploadTask
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.UUID

data class FeedPageResult(
    val videos: List<VideoItem>,
    val lastSnapshot: DocumentSnapshot?,
    val hasMore: Boolean,
)

data class UploadProgressState(
    val isUploading: Boolean = false,
    val progressFraction: Float = 0f,
    val publishedVideoId: String? = null,
    val errorMessage: String? = null,
)

class VideoPlusRepository(
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage = FirebaseStorage.getInstance(),
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> safeSnapshotFlow(
        path: String,
        upstream: Flow<T>,
    ): Flow<T> = flow {
        val uid = requireUserId()
        emitAll(
            upstream.catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(ex, OperationType.LIST, path)
                }
                throw error
            }
        )
    }

    // --- User Bootstrap & Profile ---

    suspend fun ensureUserProfileInitialized(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        return try {
            val publicRef = db.collection("users").document(uid)
            val publicSnap = publicRef.get().await()
            if (!publicSnap.exists()) {
                val safeDisplayName = (user.displayName?.takeIf { it.isNotBlank() } ?: "Video Plus User").take(80)
                val safeUsername = (user.email?.substringBefore("@") ?: "user_${uid.take(6)}")
                    .replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
                    .take(36)
                    .ifBlank { "creator_${uid.take(6)}" }
                val publicPayload = mapOf(
                    "userId" to uid,
                    "displayName" to safeDisplayName,
                    "username" to safeUsername,
                    "bio" to "",
                    "avatarUrl" to user.photoUrl?.toString()?.take(900),
                    "subscribersCount" to 0L,
                    "videosCount" to 0L,
                    "banned" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                publicRef.set(publicPayload).await()
            }

            val privateRef = publicRef.collection("private").document("info")
            val privateSnap = privateRef.get().await()
            if (!privateSnap.exists()) {
                val privatePayload = mapOf(
                    "userId" to uid,
                    "email" to (user.email ?: "").take(200),
                    "languageCode" to "ar",
                    "themeMode" to ThemeModePreference.SYSTEM.raw,
                    "locationConsent" to false,
                    "blockedUserIds" to emptyList<String>(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                privateRef.set(privatePayload).await()
            }

            // Best-effort FCM token sync
            try {
                @Suppress("DEPRECATION")
                val token = FirebaseMessaging.getInstance().token.await()
                if (!token.isNullOrBlank()) {
                    privateRef.update(
                        mapOf(
                            "fcmToken" to token.take(500),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } catch (e: Exception) {
                Log.w(TAG, "FCM token sync skipped: ${e.message}")
            }

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid")
            Result.failure(e)
        }
    }

    fun observePublicProfile(userId: String): Flow<PublicProfile?> =
        safeSnapshotFlow(
            path = "users/$userId",
            upstream = db.collection("users").document(userId)
                .snapshots()
                .map { snap -> snap.toObject(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    fun observePrivateAccount(userId: String): Flow<PrivateAccountInfo?> =
        safeSnapshotFlow(
            path = "users/$userId/private/info",
            upstream = db.collection("users").document(userId)
                .collection("private").document("info")
                .snapshots()
                .map { snap -> snap.toObject(PrivateAccountInfo::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    suspend fun updateProfile(displayName: String, username: String, bio: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val cleanDisplay = displayName.trim().take(80)
        val cleanUsername = username.trim().take(40)
        val cleanBio = bio.trim().take(300)
        if (cleanDisplay.isEmpty() || cleanUsername.length < 2) {
            return Result.failure(IllegalArgumentException("Display name or username invalid"))
        }
        return try {
            db.collection("users").document(uid)
                .update(
                    mapOf(
                        "displayName" to cleanDisplay,
                        "username" to cleanUsername,
                        "bio" to cleanBio,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid")
            Result.failure(e)
        }
    }

    suspend fun syncAccountPreferences(languageCode: String, themeMode: ThemeModePreference, locationConsent: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid).collection("private").document("info")
                .update(
                    mapOf(
                        "languageCode" to if (languageCode == "en") "en" else "ar",
                        "themeMode" to themeMode.raw,
                        "locationConsent" to locationConsent,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/info")
            Result.failure(e)
        }
    }

    suspend fun checkIsAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        if (user.email.equals(BOOTSTRAP_ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified) {
            return true
        }
        return try {
            val snap = db.collection("admins").document(user.uid).get().await()
            snap.exists()
        } catch (_: Exception) {
            false
        }
    }

    suspend fun deleteAccountAndData(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        return try {
            val userDoc = db.collection("users").document(uid)
            val subCollections = listOf("private", "saved", "history", "subscriptions", "notifications", "wallet")
            for (sub in subCollections) {
                val docs = userDoc.collection(sub).get().await()
                for (doc in docs.documents) {
                    doc.reference.delete().await()
                }
            }
            userDoc.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$uid")
            Result.failure(e)
        }
    }

    // --- Video Feed, Pagination & Search ---

    fun observePublicVideos(limit: Long = 30L): Flow<List<VideoItem>> =
        safeSnapshotFlow(
            path = "videos",
            upstream = db.collection("videos")
                .whereEqualTo("privacy", VideoPrivacy.PUBLIC.raw)
                .whereEqualTo("status", "ACTIVE")
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun fetchPublicVideosPage(lastSnapshot: DocumentSnapshot?, pageSize: Long = 15L): Result<FeedPageResult> {
        return try {
            requireUserId()
            var query = db.collection("videos")
                .whereEqualTo("privacy", VideoPrivacy.PUBLIC.raw)
                .whereEqualTo("status", "ACTIVE")
                .limit(pageSize)
            if (lastSnapshot != null) {
                query = query.startAfter(lastSnapshot)
            }
            val snap = query.get().await()
            val items = snap.toObjects(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            Result.success(
                FeedPageResult(
                    videos = items,
                    lastSnapshot = snap.documents.lastOrNull(),
                    hasMore = snap.size() >= pageSize,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "videos")
            Result.failure(e)
        }
    }

    fun observeMyVideos(userId: String): Flow<List<VideoItem>> =
        safeSnapshotFlow(
            path = "videos",
            upstream = db.collection("videos")
                .whereEqualTo("authorId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "ACTIVE" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeVideo(videoId: String): Flow<VideoItem?> =
        safeSnapshotFlow(
            path = "videos/$videoId",
            upstream = db.collection("videos").document(videoId)
                .snapshots()
                .map { snap -> snap.toObject(VideoItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    // --- Resumable Upload (Firebase Storage + Firestore) ---

    suspend fun uploadAndPublishVideo(
        context: Context,
        videoUri: Uri,
        thumbnailUri: Uri?,
        title: String,
        description: String,
        category: String,
        privacy: VideoPrivacy,
        shortVideo: Boolean,
        durationSec: Long,
        locationLabel: String?,
        qualityLabels: List<String> = listOf("1080p", "480p", "360p", "Data Saver"),
        onProgress: (Float) -> Unit,
        onTaskCreated: (UploadTask) -> Unit,
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val videoId = "vid_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        return try {
            val profile = db.collection("users").document(uid).get().await()
                .toObject(PublicProfile::class.java)
            if (profile?.banned == true) {
                return Result.failure(IllegalStateException("Account is suspended"))
            }

            // 1. Compress & upload thumbnail if provided (with free Firestore data-URI fallback if Storage bucket isn't initialized)
            var thumbnailDownloadUrl = ""
            if (thumbnailUri != null) {
                val compressedBytes = compressThumbnail(context, thumbnailUri, PlaybackQualityMode.MEDIUM)
                if (compressedBytes != null) {
                    thumbnailDownloadUrl = uploadImageOrFallback(
                        storagePath = "thumbnails/$uid/$videoId.jpg",
                        bytes = compressedBytes,
                        fallbackAllowed = true,
                    ).orEmpty()
                }
            }

            // 2. Resumable upload for video file with explicit video/* MIME metadata
            val videoMimeType = context.contentResolver.getType(videoUri)
                ?.takeIf { it.startsWith("video/") }
                ?: "video/mp4"
            val videoMeta = StorageMetadata.Builder()
                .setContentType(videoMimeType)
                .build()
            val videoRef = storage.reference.child("videos/$uid/$videoId.mp4")
            val uploadTask = videoRef.putFile(videoUri, videoMeta)
            onTaskCreated(uploadTask)
            uploadTask.addOnProgressListener { snap ->
                val total = snap.totalByteCount.coerceAtLeast(1L)
                onProgress((snap.bytesTransferred.toFloat() / total.toFloat()).coerceIn(0f, 1f))
            }
            uploadTask.await()
            val videoDownloadUrl = videoRef.downloadUrl.await().toString()

            // 3. Create Firestore document matching rules 1:1
            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: "Creator").take(80)
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to authorName,
                "authorAvatarUrl" to (profile?.avatarUrl ?: user.photoUrl?.toString())?.take(900),
                "title" to title.trim().take(160),
                "description" to description.trim().take(2000),
                "category" to category.ifBlank { "general" }.take(60),
                "videoUrl" to videoDownloadUrl.take(1200),
                "thumbnailUrl" to thumbnailDownloadUrl.take(1200),
                "privacy" to privacy.raw,
                "shortVideo" to shortVideo,
                "durationSec" to durationSec.coerceIn(0L, 86400L),
                "viewsCount" to 0L,
                "likesCount" to 0L,
                "dislikesCount" to 0L,
                "commentsCount" to 0L,
                "locationLabel" to locationLabel?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "qualityLabels" to qualityLabels.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(5).ifEmpty { listOf("Auto", "480p", "360p") },
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("videos").document(videoId).set(payload).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "videosCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageException) {
            Log.e(
                TAG,
                "Firebase Storage error (bucket=${storage.reference.bucket}, code=${e.errorCode}, http=${e.httpResultCode}): ${e.message}",
                e
            )
            Result.failure(
                IllegalStateException(
                    "${e.localizedMessage ?: "Storage upload failed"} (bucket: ${storage.reference.bucket}, code: ${e.errorCode})",
                    e
                )
            )
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "videos/$videoId")
            Result.failure(e)
        }
    }

    suspend fun publishCloudUrlVideo(
        videoUrl: String,
        thumbnailUrl: String?,
        title: String,
        description: String,
        category: String,
        privacy: VideoPrivacy,
        shortVideo: Boolean,
        durationSec: Long,
        locationLabel: String?,
        qualityLabels: List<String> = listOf("1080p", "480p", "360p", "Data Saver"),
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val cleanVideoUrl = videoUrl.trim().take(1200)
        if (!cleanVideoUrl.startsWith("https://", ignoreCase = true) || !Patterns.WEB_URL.matcher(cleanVideoUrl).matches()) {
            return Result.failure(IllegalArgumentException("Please enter a valid HTTPS cloud video URL."))
        }
        val cleanThumbUrl = thumbnailUrl?.trim()?.take(1200).orEmpty()
        if (cleanThumbUrl.isNotEmpty() && (!cleanThumbUrl.startsWith("https://", ignoreCase = true) || !Patterns.WEB_URL.matcher(cleanThumbUrl).matches())) {
            return Result.failure(IllegalArgumentException("Thumbnail URL must be a valid HTTPS link."))
        }
        val videoId = "vid_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        return try {
            val profile = db.collection("users").document(uid).get().await()
                .toObject(PublicProfile::class.java)
            if (profile?.banned == true) {
                return Result.failure(IllegalStateException("Account is suspended"))
            }
            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: "Creator").take(80)
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to authorName,
                "authorAvatarUrl" to (profile?.avatarUrl ?: user.photoUrl?.toString())?.take(900),
                "title" to title.trim().take(160),
                "description" to description.trim().take(2000),
                "category" to category.ifBlank { "general" }.take(60),
                "videoUrl" to cleanVideoUrl,
                "thumbnailUrl" to cleanThumbUrl,
                "privacy" to privacy.raw,
                "shortVideo" to shortVideo,
                "durationSec" to durationSec.coerceIn(0L, 86400L),
                "viewsCount" to 0L,
                "likesCount" to 0L,
                "dislikesCount" to 0L,
                "commentsCount" to 0L,
                "locationLabel" to locationLabel?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "qualityLabels" to qualityLabels.map { it.trim().take(40) }.filter { it.isNotEmpty() }.take(5).ifEmpty { listOf("Auto", "480p", "360p") },
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("videos").document(videoId).set(payload).await()
            db.collection("users").document(uid).update(
                mapOf(
                    "videosCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "videos/$videoId")
            Result.failure(e)
        }
    }

    private suspend fun compressThumbnail(
        context: Context,
        uri: Uri,
        qualityMode: PlaybackQualityMode = PlaybackQualityMode.MEDIUM,
    ): ByteArray? = withContext(Dispatchers.IO) {
        try {
            val stream = context.contentResolver.openInputStream(uri) ?: return@withContext null
            val bitmap = stream.use { BitmapFactory.decodeStream(it) } ?: return@withContext null
            val result = compressBitmap(bitmap, qualityMode)
            bitmap.recycle()
            result
        } catch (e: Exception) {
            Log.w(TAG, "Image compression failed: ${e.message}")
            null
        }
    }

    private fun compressBitmap(
        bitmap: Bitmap,
        qualityMode: PlaybackQualityMode,
    ): ByteArray? {
        return try {
            val targetMaxDim = when (qualityMode) {
                PlaybackQualityMode.HIGH -> 1280
                PlaybackQualityMode.HD_720 -> 1024
                PlaybackQualityMode.MEDIUM -> 800
                PlaybackQualityMode.LOW -> 600
                PlaybackQualityMode.DATA_SAVER -> 420
                PlaybackQualityMode.AUTO -> 960
            }
            val startJpegQuality = when (qualityMode) {
                PlaybackQualityMode.HIGH -> 84
                PlaybackQualityMode.HD_720 -> 80
                PlaybackQualityMode.MEDIUM -> 76
                PlaybackQualityMode.LOW -> 70
                PlaybackQualityMode.DATA_SAVER -> 60
                PlaybackQualityMode.AUTO -> 78
            }
            val scale = minOf(targetMaxDim.toFloat() / bitmap.width, targetMaxDim.toFloat() / bitmap.height, 1f)
            val scaled = if (scale < 1f) {
                Bitmap.createScaledBitmap(
                    bitmap,
                    (bitmap.width * scale).toInt().coerceAtLeast(1),
                    (bitmap.height * scale).toInt().coerceAtLeast(1),
                    true
                )
            } else {
                bitmap
            }
            val out = ByteArrayOutputStream()
            var q = startJpegQuality
            scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
            // Keep under ~300KB raw so Base64 stays comfortably below Firestore's 1MB doc cap
            while (out.size() > 280_000 && q > 42) {
                out.reset()
                q -= 10
                scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
            }
            if (scaled !== bitmap) scaled.recycle()
            out.toByteArray()
        } catch (e: Exception) {
            Log.w(TAG, "Bitmap compression failed: ${e.message}")
            null
        }
    }

    private suspend fun uploadImageOrFallback(
        storagePath: String,
        bytes: ByteArray,
        fallbackAllowed: Boolean = true,
    ): String? {
        return try {
            val ref = storage.reference.child(storagePath)
            val meta = StorageMetadata.Builder()
                .setContentType("image/jpeg")
                .build()
            ref.putBytes(bytes, meta).await()
            ref.downloadUrl.await().toString()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Storage image upload failed ($storagePath), using Firestore inline fallback: ${e.message}")
            if (fallbackAllowed) {
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                if (b64.length <= 440_000) "data:image/jpeg;base64,$b64" else null
            } else {
                null
            }
        }
    }

    // --- Cloud Photo Posts & Channels Discovery ---

    fun observePublicPhotoPosts(limit: Long = 30L): Flow<List<PhotoPost>> =
        safeSnapshotFlow(
            path = "photo_posts",
            upstream = db.collection("photo_posts")
                .whereEqualTo("privacy", VideoPrivacy.PUBLIC.raw)
                .whereEqualTo("status", "ACTIVE")
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhotoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeMyPhotoPosts(userId: String): Flow<List<PhotoPost>> =
        safeSnapshotFlow(
            path = "photo_posts",
            upstream = db.collection("photo_posts")
                .whereEqualTo("authorId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhotoPost::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .filter { it.status == "ACTIVE" }
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeDiscoverChannels(limit: Long = 40L): Flow<List<PublicProfile>> =
        safeSnapshotFlow(
            path = "users",
            upstream = db.collection("users")
                .whereEqualTo("banned", false)
                .limit(limit)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.subscribersCount }
                }
        )

    suspend fun publishPhotoPost(
        context: Context,
        imageUri: Uri?,
        capturedBitmap: Bitmap?,
        directImageUrl: String?,
        title: String,
        caption: String,
        category: String,
        privacy: VideoPrivacy,
        qualityMode: PlaybackQualityMode,
        locationLabel: String?,
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val postId = "img_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val qualityLabel = when (qualityMode) {
            PlaybackQualityMode.HIGH -> "1080p HD"
            PlaybackQualityMode.HD_720 -> "720p HD"
            PlaybackQualityMode.MEDIUM -> "480p"
            PlaybackQualityMode.LOW -> "360p"
            PlaybackQualityMode.DATA_SAVER -> "240p Data Saver"
            PlaybackQualityMode.AUTO -> "Auto HD"
        }
        return try {
            val profile = db.collection("users").document(uid).get().await()
                .toObject(PublicProfile::class.java)
            if (profile?.banned == true) {
                return Result.failure(IllegalStateException("Account is suspended"))
            }

            val resolvedUrl: String = when {
                !directImageUrl.isNullOrBlank() -> {
                    val clean = directImageUrl.trim().take(1200)
                    if (!clean.startsWith("https://", ignoreCase = true) || !Patterns.WEB_URL.matcher(clean).matches()) {
                        return Result.failure(IllegalArgumentException("Please enter a valid HTTPS image URL."))
                    }
                    clean
                }
                capturedBitmap != null -> {
                    val bytes = withContext(Dispatchers.IO) { compressBitmap(capturedBitmap, qualityMode) }
                        ?: return Result.failure(IllegalStateException("Failed to process camera image"))
                    uploadImageOrFallback("photos/$uid/$postId.jpg", bytes, fallbackAllowed = true)
                        ?: return Result.failure(IllegalStateException("Image too large to save to cloud"))
                }
                imageUri != null -> {
                    val bytes = compressThumbnail(context, imageUri, qualityMode)
                        ?: return Result.failure(IllegalStateException("Failed to read selected photo"))
                    uploadImageOrFallback("photos/$uid/$postId.jpg", bytes, fallbackAllowed = true)
                        ?: return Result.failure(IllegalStateException("Image too large to save to cloud"))
                }
                else -> return Result.failure(IllegalArgumentException("Please select or capture a photo first"))
            }

            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() }
                ?: user.displayName?.takeIf { it.isNotBlank() }
                ?: "Creator").take(80)
            val payload = mapOf(
                "authorId" to uid,
                "authorName" to authorName,
                "authorAvatarUrl" to (profile?.avatarUrl ?: user.photoUrl?.toString())?.take(900),
                "title" to title.trim().take(160),
                "caption" to caption.trim().take(2000),
                "category" to category.ifBlank { "general" }.take(60),
                "imageUrl" to resolvedUrl.take(580_000),
                "qualityLabel" to qualityLabel,
                "privacy" to privacy.raw,
                "likesCount" to 0L,
                "commentsCount" to 0L,
                "locationLabel" to locationLabel?.trim()?.take(120)?.takeIf { it.isNotEmpty() },
                "status" to "ACTIVE",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("photo_posts").document(postId).set(payload).await()
            Result.success(postId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "photo_posts/$postId")
            Result.failure(e)
        }
    }

    suspend fun togglePhotoLike(postId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val postRef = db.collection("photo_posts").document(postId)
        val likeRef = postRef.collection("likes").document(uid)
        return try {
            db.runTransaction { tx ->
                val postSnap = tx.get(postRef)
                val likeSnap = tx.get(likeRef)
                val currentLikes = (postSnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
                if (likeSnap.exists()) {
                    tx.delete(likeRef)
                    tx.update(
                        postRef,
                        mapOf(
                            "likesCount" to (currentLikes - 1L).coerceAtLeast(0L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                } else {
                    tx.set(
                        likeRef,
                        mapOf(
                            "userId" to uid,
                            "postId" to postId,
                            "createdAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    tx.update(
                        postRef,
                        mapOf(
                            "likesCount" to currentLikes + 1L,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "photo_posts/$postId/likes/$uid")
            Result.failure(e)
        }
    }

    fun observePhotoComments(postId: String): Flow<List<PhotoPostComment>> =
        safeSnapshotFlow(
            path = "photo_posts/$postId/comments",
            upstream = db.collection("photo_posts").document(postId)
                .collection("comments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PhotoPostComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun addPhotoComment(post: PhotoPost, text: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Empty comment"))
        val commentId = "pcmt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return try {
            val profile = db.collection("users").document(uid).get().await().toObject(PublicProfile::class.java)
            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() } ?: user.displayName ?: "User").take(80)
            val payload = mapOf(
                "postId" to post.id,
                "authorId" to uid,
                "authorName" to authorName,
                "authorAvatarUrl" to (profile?.avatarUrl ?: user.photoUrl?.toString())?.take(900),
                "text" to cleanText,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            db.collection("photo_posts").document(post.id).collection("comments").document(commentId)
                .set(payload).await()
            db.collection("photo_posts").document(post.id)
                .update(
                    mapOf(
                        "commentsCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            if (post.authorId != uid) {
                sendInboxNotification(
                    targetUserId = post.authorId,
                    title = authorName,
                    body = cleanText.take(160),
                    type = NotificationType.COMMENT,
                    targetVideoId = null,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "photo_posts/${post.id}/comments/$commentId")
            Result.failure(e)
        }
    }

    // --- Cloud Chats ("المحادثات") ---

    fun observeMyChats(userId: String): Flow<List<ChatThread>> =
        safeSnapshotFlow(
            path = "chats",
            upstream = db.collection("chats")
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
        )

    fun observeChatThread(chatId: String): Flow<ChatThread?> =
        safeSnapshotFlow(
            path = "chats/$chatId",
            upstream = db.collection("chats").document(chatId)
                .snapshots()
                .map { snap -> snap.toObject(ChatThread::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    suspend fun getOrCreateDirectChat(otherUser: PublicProfile): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        if (otherUser.userId.isBlank() || otherUser.userId == uid) {
            return Result.failure(IllegalArgumentException("Choose another channel to start a conversation"))
        }
        val sortedIds = listOf(uid, otherUser.userId).sorted()
        val chatId = "chat_${sortedIds[0]}_${sortedIds[1]}".take(120)
        return try {
            val chatRef = db.collection("chats").document(chatId)
            val snap = chatRef.get().await()
            if (!snap.exists()) {
                val myProfile = db.collection("users").document(uid).get().await().toObject(PublicProfile::class.java)
                val myName = (myProfile?.displayName?.takeIf { it.isNotBlank() } ?: user.displayName ?: "Creator").take(80)
                val myAvatar = (myProfile?.avatarUrl ?: user.photoUrl?.toString())?.take(900).orEmpty()
                val otherName = otherUser.displayName.ifBlank { otherUser.username }.take(80)
                val otherAvatar = (otherUser.avatarUrl ?: "").take(900)
                val payload = mapOf(
                    "participantIds" to sortedIds,
                    "participantNames" to mapOf(uid to myName, otherUser.userId to otherName),
                    "participantAvatars" to mapOf(uid to myAvatar, otherUser.userId to otherAvatar),
                    "lastMessage" to "",
                    "lastSenderId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                chatRef.set(payload).await()
            }
            Result.success(chatId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "chats/$chatId")
            Result.failure(e)
        }
    }

    fun observeChatMessages(chatId: String, userId: String): Flow<List<ChatMessage>> =
        safeSnapshotFlow(
            path = "chats/$chatId/messages",
            upstream = db.collection("chats").document(chatId)
                .collection("messages")
                .whereArrayContains("participantIds", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.createdAt?.seconds ?: Long.MAX_VALUE }
                }
        )

    suspend fun sendChatMessage(
        context: Context,
        chatId: String,
        text: String,
        imageUri: Uri? = null,
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val cleanText = text.trim().take(2000)
        if (cleanText.isEmpty() && imageUri == null) {
            return Result.failure(IllegalArgumentException("Enter a message or attach an image"))
        }
        val msgId = "msg_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        return try {
            val chatRef = db.collection("chats").document(chatId)
            val threadSnap = chatRef.get().await()
            val thread = threadSnap.toObject(ChatThread::class.java)
                ?: return Result.failure(IllegalStateException("Conversation not found"))
            if (uid !in thread.participantIds) {
                return Result.failure(IllegalStateException("Not a participant in this chat"))
            }

            var uploadedImageUrl: String? = null
            if (imageUri != null) {
                val bytes = compressThumbnail(context, imageUri, PlaybackQualityMode.MEDIUM)
                if (bytes != null) {
                    uploadedImageUrl = uploadImageOrFallback("chat_media/$uid/$msgId.jpg", bytes, fallbackAllowed = true)
                }
            }

            val profile = db.collection("users").document(uid).get().await().toObject(PublicProfile::class.java)
            val senderName = (profile?.displayName?.takeIf { it.isNotBlank() } ?: user.displayName ?: "User").take(80)
            val msgPayload = mapOf(
                "chatId" to chatId,
                "senderId" to uid,
                "senderName" to senderName,
                "senderAvatarUrl" to (profile?.avatarUrl ?: user.photoUrl?.toString())?.take(900),
                "participantIds" to thread.participantIds,
                "text" to cleanText,
                "imageUrl" to uploadedImageUrl?.take(540_000),
                "createdAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            chatRef.collection("messages").document(msgId).set(msgPayload).await()

            val preview = if (cleanText.isNotEmpty()) cleanText.take(160) else "📷 Photo"
            chatRef.update(
                mapOf(
                    "lastMessage" to preview,
                    "lastSenderId" to uid,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            val recipientId = thread.participantIds.firstOrNull { it != uid }
            if (!recipientId.isNullOrBlank()) {
                sendInboxNotification(
                    targetUserId = recipientId,
                    title = senderName,
                    body = preview,
                    type = NotificationType.CHAT_MESSAGE,
                    targetVideoId = null,
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "chats/$chatId/messages/$msgId")
            Result.failure(e)
        }
    }

    // --- Player Views, History & Social Interactions ---

    suspend fun recordViewAndHistory(video: VideoItem, positionMs: Long = 0L): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val safeThumb = video.thumbnailUrl.takeIf { !it.startsWith("data:") }?.take(900) ?: ""
        return try {
            db.collection("videos").document(video.id)
                .update(
                    mapOf(
                        "viewsCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            val histRef = db.collection("users").document(uid).collection("history").document(video.id)
            val existing = histRef.get().await()
            if (existing.exists()) {
                histRef.update(
                    mapOf(
                        "title" to video.title.take(160),
                        "thumbnailUrl" to safeThumb,
                        "authorName" to video.authorName.take(80),
                        "durationSec" to video.durationSec.coerceIn(0L, 86400L),
                        "watchedPositionMs" to positionMs.coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                histRef.set(
                    mapOf(
                        "userId" to uid,
                        "videoId" to video.id,
                        "title" to video.title.take(160),
                        "thumbnailUrl" to safeThumb,
                        "authorName" to video.authorName.take(80),
                        "durationSec" to video.durationSec.coerceIn(0L, 86400L),
                        "watchedPositionMs" to positionMs.coerceAtLeast(0L),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            if (positionMs == 0L) {
                awardViewerWatchPoints(uid)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "videos/${video.id}")
            Result.failure(e)
        }
    }

    private suspend fun awardViewerWatchPoints(uid: String) {
        try {
            val configSnap = db.collection("monetization_config").document("default").get().await()
            val config = configSnap.toObject(MonetizationConfig::class.java) ?: MonetizationConfig()
            if (!config.monetizationEnabled) return
            val pointsGain = config.viewerPointsPerWatch.coerceIn(0L, 10L)

            val walletRef = db.collection("users").document(uid).collection("wallet").document("summary")
            val walletSnap = walletRef.get().await()
            if (!walletSnap.exists()) {
                walletRef.set(
                    mapOf(
                        "userId" to uid,
                        "watchedCount" to 0L,
                        "viewerPoints" to 0L,
                        "bonusEarnedCents" to 0L,
                        "paidOutCents" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            walletRef.update(
                mapOf(
                    "watchedCount" to FieldValue.increment(1L),
                    "viewerPoints" to FieldValue.increment(pointsGain),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
        } catch (e: Exception) {
            Log.w(TAG, "Viewer points update skipped: ${e.message}")
        }
    }

    fun observeUserVote(videoId: String, userId: String): Flow<VoteType?> =
        safeSnapshotFlow(
            path = "videos/$videoId/votes/$userId",
            upstream = db.collection("videos").document(videoId)
                .collection("votes").document(userId)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else VoteType.fromRaw(snap.getString("voteType"))
                }
        )

    suspend fun toggleVote(videoId: String, targetVote: VoteType): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val videoRef = db.collection("videos").document(videoId)
        val voteRef = videoRef.collection("votes").document(uid)
        return try {
            db.runTransaction { tx ->
                val videoSnap = tx.get(videoRef)
                val voteSnap = tx.get(voteRef)
                val currentLikes = (videoSnap.getLong("likesCount") ?: 0L).coerceAtLeast(0L)
                val currentDislikes = (videoSnap.getLong("dislikesCount") ?: 0L).coerceAtLeast(0L)
                val existingType = if (voteSnap.exists()) VoteType.fromRaw(voteSnap.getString("voteType")) else null

                var likeDelta = 0L
                var dislikeDelta = 0L

                when {
                    existingType == targetVote -> {
                        tx.delete(voteRef)
                        if (targetVote == VoteType.LIKE) likeDelta = -1L else dislikeDelta = -1L
                    }
                    existingType == null -> {
                        tx.set(
                            voteRef,
                            mapOf(
                                "userId" to uid,
                                "videoId" to videoId,
                                "voteType" to targetVote.raw,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        if (targetVote == VoteType.LIKE) likeDelta = 1L else dislikeDelta = 1L
                    }
                    else -> {
                        tx.update(
                            voteRef,
                            mapOf(
                                "voteType" to targetVote.raw,
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        )
                        if (targetVote == VoteType.LIKE) {
                            likeDelta = 1L
                            dislikeDelta = -1L
                        } else {
                            likeDelta = -1L
                            dislikeDelta = 1L
                        }
                    }
                }

                tx.update(
                    videoRef,
                    mapOf(
                        "likesCount" to (currentLikes + likeDelta).coerceAtLeast(0L),
                        "dislikesCount" to (currentDislikes + dislikeDelta).coerceAtLeast(0L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
            }.await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "videos/$videoId/votes/$uid")
            Result.failure(e)
        }
    }

    fun observeComments(videoId: String): Flow<List<VideoComment>> =
        safeSnapshotFlow(
            path = "videos/$videoId/comments",
            upstream = db.collection("videos").document(videoId)
                .collection("comments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoComment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun addComment(
        video: VideoItem,
        text: String,
        parentCommentId: String? = null,
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val cleanText = text.trim().take(1000)
        if (cleanText.isEmpty()) return Result.failure(IllegalArgumentException("Empty comment"))
        val commentId = "cmt_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return try {
            val profile = db.collection("users").document(uid).get().await().toObject(PublicProfile::class.java)
            val authorName = (profile?.displayName?.takeIf { it.isNotBlank() } ?: user.displayName ?: "User").take(80)
            val payload = mapOf(
                "videoId" to video.id,
                "authorId" to uid,
                "authorName" to authorName,
                "authorAvatarUrl" to (profile?.avatarUrl ?: user.photoUrl?.toString())?.take(900),
                "text" to cleanText,
                "parentCommentId" to parentCommentId?.take(128),
                "likesCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }

            db.collection("videos").document(video.id).collection("comments").document(commentId)
                .set(payload).await()
            db.collection("videos").document(video.id)
                .update(
                    mapOf(
                        "commentsCount" to FieldValue.increment(1L),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()

            if (video.authorId != uid) {
                sendInboxNotification(
                    targetUserId = video.authorId,
                    title = authorName,
                    body = cleanText.take(160),
                    type = NotificationType.COMMENT,
                    targetVideoId = video.id
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "videos/${video.id}/comments/$commentId")
            Result.failure(e)
        }
    }

    suspend fun toggleSaveVideo(video: VideoItem, currentlySaved: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val ref = db.collection("users").document(uid).collection("saved").document(video.id)
        return try {
            if (currentlySaved) {
                ref.delete().await()
            } else {
                val safeThumb = video.thumbnailUrl.takeIf { !it.startsWith("data:") }?.take(900) ?: ""
                val payload = mapOf(
                    "userId" to uid,
                    "videoId" to video.id,
                    "title" to video.title.take(160),
                    "thumbnailUrl" to safeThumb,
                    "authorName" to video.authorName.take(80),
                    "durationSec" to video.durationSec.coerceIn(0L, 86400L),
                    "shortVideo" to video.shortVideo,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                ref.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/saved/${video.id}")
            Result.failure(e)
        }
    }

    fun observeSavedVideos(userId: String): Flow<List<SavedVideoRef>> =
        safeSnapshotFlow(
            path = "users/$userId/saved",
            upstream = db.collection("users").document(userId).collection("saved")
                .snapshots()
                .map { snap ->
                    snap.toObjects(SavedVideoRef::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeWatchHistory(userId: String): Flow<List<WatchHistoryItem>> =
        safeSnapshotFlow(
            path = "users/$userId/history",
            upstream = db.collection("users").document(userId).collection("history")
                .snapshots()
                .map { snap ->
                    snap.toObjects(WatchHistoryItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: 0L }
                }
        )

    fun observeSubscriptions(userId: String): Flow<List<Subscription>> =
        safeSnapshotFlow(
            path = "users/$userId/subscriptions",
            upstream = db.collection("users").document(userId).collection("subscriptions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun toggleSubscription(
        channelId: String,
        channelName: String,
        channelAvatarUrl: String?,
        currentlySubscribed: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (channelId == uid) return Result.failure(IllegalArgumentException("Cannot subscribe to own channel"))
        val subRef = db.collection("users").document(uid).collection("subscriptions").document(channelId)
        val channelRef = db.collection("users").document(channelId)
        return try {
            if (currentlySubscribed) {
                subRef.delete().await()
                val chSnap = channelRef.get().await()
                if (chSnap.exists() && (chSnap.getLong("subscribersCount") ?: 0L) > 0L) {
                    channelRef.update(
                        mapOf(
                            "subscribersCount" to FieldValue.increment(-1L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
            } else {
                val payload = mapOf(
                    "userId" to uid,
                    "channelId" to channelId,
                    "channelName" to channelName.take(80),
                    "channelAvatarUrl" to channelAvatarUrl?.take(900),
                    "createdAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                subRef.set(payload).await()
                if (channelRef.get().await().exists()) {
                    channelRef.update(
                        mapOf(
                            "subscribersCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
                }
                val myName = auth.currentUser?.displayName ?: "Creator"
                sendInboxNotification(
                    targetUserId = channelId,
                    title = myName,
                    body = "Subscribed to your channel",
                    type = NotificationType.SUBSCRIPTION,
                    targetVideoId = null
                )
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "users/$uid/subscriptions/$channelId")
            Result.failure(e)
        }
    }

    suspend fun toggleBlockUser(targetUserId: String, block: Boolean): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        if (targetUserId == uid) return Result.failure(IllegalArgumentException("Cannot block yourself"))
        val ref = db.collection("users").document(uid).collection("private").document("info")
        return try {
            val op = if (block) FieldValue.arrayUnion(targetUserId) else FieldValue.arrayRemove(targetUserId)
            ref.update(
                mapOf(
                    "blockedUserIds" to op,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/private/info")
            Result.failure(e)
        }
    }

    suspend fun reportVideo(video: VideoItem, reason: String, details: String?): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val reportId = "rep_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return try {
            val payload = mapOf(
                "reporterId" to uid,
                "videoId" to video.id,
                "videoTitle" to video.title.take(160),
                "targetUserId" to video.authorId,
                "reason" to reason.trim().take(120).ifBlank { "Inappropriate content" },
                "details" to details?.trim()?.take(500)?.takeIf { it.isNotEmpty() },
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            db.collection("reports").document(reportId).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "reports/$reportId")
            Result.failure(e)
        }
    }

    // --- Notifications ---

    fun observeNotifications(userId: String): Flow<List<AppNotification>> =
        safeSnapshotFlow(
            path = "users/$userId/notifications",
            upstream = db.collection("users").document(userId).collection("notifications")
                .snapshots()
                .map { snap ->
                    snap.toObjects(AppNotification::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            db.collection("users").document(uid)
                .collection("notifications").document(notificationId)
                .update("readFlag", true).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$uid/notifications/$notificationId")
            Result.failure(e)
        }
    }

    private suspend fun sendInboxNotification(
        targetUserId: String,
        title: String,
        body: String,
        type: NotificationType,
        targetVideoId: String?,
    ) {
        val notifId = "ntf_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val payload = mapOf(
            "userId" to targetUserId,
            "title" to title.take(120),
            "body" to body.take(500),
            "type" to type.raw,
            "targetVideoId" to targetVideoId?.take(128),
            "readFlag" to false,
            "createdAt" to FieldValue.serverTimestamp(),
        ).filterValues { it != null }
        try {
            db.collection("users").document(targetUserId)
                .collection("notifications").document(notifId)
                .set(payload).await()
        } catch (e: Exception) {
            Log.w(TAG, "Inbox notification skipped: ${e.message}")
        }
    }

    // --- Cloud Categories, Announcements & App Update Config ---

    fun observeCategories(): Flow<List<VideoCategory>> =
        safeSnapshotFlow(
            path = "categories",
            upstream = db.collection("categories")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoCategory::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.sortOrder }
                }
        )

    fun observeAnnouncements(): Flow<List<AdminAnnouncement>> =
        safeSnapshotFlow(
            path = "announcements",
            upstream = db.collection("announcements")
                .whereEqualTo("active", true)
                .snapshots()
                .map { snap ->
                    snap.toObjects(AdminAnnouncement::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeCloudConfig(): Flow<AppCloudConfig?> =
        safeSnapshotFlow(
            path = "app_config/latest",
            upstream = db.collection("app_config").document("latest")
                .snapshots()
                .map { snap -> snap.toObject(AppCloudConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
        )

    // --- Admin Operations (Server-enforced via Firestore Rules) ---

    fun observeAllReportsForAdmin(): Flow<List<VideoReport>> =
        safeSnapshotFlow(
            path = "reports",
            upstream = db.collection("reports")
                .snapshots()
                .map { snap ->
                    snap.toObjects(VideoReport::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeAllUsersForAdmin(): Flow<List<PublicProfile>> =
        safeSnapshotFlow(
            path = "users",
            upstream = db.collection("users")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PublicProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.subscribersCount }
                }
        )

    suspend fun adminRemoveVideo(videoId: String, reportId: String? = null): Result<Unit> {
        return try {
            requireUserId()
            db.collection("videos").document(videoId)
                .update(
                    mapOf(
                        "status" to "REMOVED",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            if (!reportId.isNullOrBlank()) {
                db.collection("reports").document(reportId)
                    .update(
                        mapOf(
                            "status" to "REVIEWED",
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "videos/$videoId")
            Result.failure(e)
        }
    }

    suspend fun adminDismissReport(reportId: String): Result<Unit> {
        return try {
            requireUserId()
            db.collection("reports").document(reportId)
                .update(
                    mapOf(
                        "status" to "DISMISSED",
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "reports/$reportId")
            Result.failure(e)
        }
    }

    suspend fun adminSetUserBanned(targetUserId: String, banned: Boolean): Result<Unit> {
        return try {
            requireUserId()
            db.collection("users").document(targetUserId)
                .update(
                    mapOf(
                        "banned" to banned,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "users/$targetUserId")
            Result.failure(e)
        }
    }

    suspend fun adminCreateCategory(nameAr: String, nameEn: String, slug: String, sortOrder: Long): Result<Unit> {
        val cleanSlug = slug.trim().lowercase().replace(Regex("[^a-z0-9_\\-]"), "_").take(60)
        if (cleanSlug.isEmpty()) return Result.failure(IllegalArgumentException("Invalid slug"))
        return try {
            requireUserId()
            db.collection("categories").document(cleanSlug)
                .set(
                    mapOf(
                        "nameAr" to nameAr.trim().take(60),
                        "nameEn" to nameEn.trim().take(60),
                        "slug" to cleanSlug,
                        "sortOrder" to sortOrder.coerceIn(0L, 1000L),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "categories/$cleanSlug")
            Result.failure(e)
        }
    }

    suspend fun adminBroadcastAnnouncement(title: String, message: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val annId = "ann_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        return try {
            db.collection("announcements").document(annId)
                .set(
                    mapOf(
                        "authorId" to uid,
                        "title" to title.trim().take(120),
                        "message" to message.trim().take(1000),
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "announcements/$annId")
            Result.failure(e)
        }
    }

    suspend fun adminPublishAppUpdate(
        latestVersionCode: Long,
        latestVersionName: String,
        notesAr: String,
        notesEn: String,
        downloadUrl: String,
        forceUpdate: Boolean,
    ): Result<Unit> {
        return try {
            requireUserId()
            db.collection("app_config").document("latest")
                .set(
                    mapOf(
                        "latestVersionCode" to latestVersionCode.coerceAtLeast(1L),
                        "latestVersionName" to latestVersionName.trim().take(30),
                        "updateNotesAr" to notesAr.trim().take(500),
                        "updateNotesEn" to notesEn.trim().take(500),
                        "downloadUrl" to downloadUrl.trim().take(1000),
                        "forceUpdate" to forceUpdate,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "app_config/latest")
            Result.failure(e)
        }
    }

    // --- Monetization, Viewer Rewards & Owner Payouts ---

    fun observeMonetizationConfig(): Flow<MonetizationConfig> =
        safeSnapshotFlow(
            path = "monetization_config/default",
            upstream = db.collection("monetization_config").document("default")
                .snapshots()
                .map { snap ->
                    snap.toObject(MonetizationConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: MonetizationConfig()
                }
        )

    fun observeRewardWallet(userId: String): Flow<RewardWallet?> =
        safeSnapshotFlow(
            path = "users/$userId/wallet/summary",
            upstream = db.collection("users").document(userId)
                .collection("wallet").document("summary")
                .snapshots()
                .map { snap ->
                    snap.toObject(RewardWallet::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
        )

    fun observeMyPayoutRequests(userId: String): Flow<List<PayoutRequest>> =
        safeSnapshotFlow(
            path = "payout_requests",
            upstream = db.collection("payout_requests")
                .whereEqualTo("userId", userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    fun observeAllPayoutRequestsForAdmin(): Flow<List<PayoutRequest>> =
        safeSnapshotFlow(
            path = "payout_requests",
            upstream = db.collection("payout_requests")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PayoutRequest::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt?.seconds ?: 0L }
                }
        )

    suspend fun submitPayoutRequest(
        userName: String,
        roleType: String,
        amountCents: Long,
        payoutMethod: String,
        payoutDestination: String,
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val cleanMethod = payoutMethod.trim().take(80)
        val cleanDest = payoutDestination.trim().take(200)
        val cleanName = userName.trim().ifBlank { user.displayName ?: "User" }.take(80)
        val safeRole = if (roleType in listOf("CREATOR", "VIEWER", "OWNER")) roleType else "CREATOR"
        if (amountCents < 100L) {
            return Result.failure(IllegalArgumentException("Minimum payout request is $1.00 (100 cents)"))
        }
        if (cleanMethod.length < 2 || cleanDest.length < 3) {
            return Result.failure(IllegalArgumentException("Please enter payout method and account details"))
        }
        val reqId = "pay_${UUID.randomUUID().toString().replace("-", "").take(18)}"
        return try {
            val payload = mapOf(
                "userId" to uid,
                "userName" to cleanName,
                "userEmail" to (user.email ?: "").take(200),
                "roleType" to safeRole,
                "amountCents" to amountCents.coerceIn(100L, 100_000_000L),
                "payoutMethod" to cleanMethod,
                "payoutDestination" to cleanDest,
                "status" to "PENDING",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("payout_requests").document(reqId).set(payload).await()
            Result.success(reqId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "payout_requests/$reqId")
            Result.failure(e)
        }
    }

    suspend fun adminSaveMonetizationConfig(config: MonetizationConfig): Result<Unit> {
        val sum = config.ownerSharePercent + config.creatorSharePercent + config.viewerSharePercent
        if (sum != 100L) {
            return Result.failure(IllegalArgumentException("Share percentages must add up to 100%"))
        }
        return try {
            requireUserId()
            val payload = mapOf(
                "ownerEmail" to config.ownerEmail.trim().ifBlank { BOOTSTRAP_ADMIN_EMAIL }.take(200),
                "ownerSharePercent" to config.ownerSharePercent.coerceIn(0L, 100L),
                "creatorSharePercent" to config.creatorSharePercent.coerceIn(0L, 100L),
                "viewerSharePercent" to config.viewerSharePercent.coerceIn(0L, 100L),
                "usdPer1000ViewsCents" to config.usdPer1000ViewsCents.coerceIn(1L, 100_000L),
                "viewerPointsPerWatch" to config.viewerPointsPerWatch.coerceIn(0L, 100L),
                "minPayoutCents" to config.minPayoutCents.coerceIn(100L, 1_000_000L),
                "payoutMethodNote" to config.payoutMethodNote.trim().take(300),
                "monetizationEnabled" to config.monetizationEnabled,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            db.collection("monetization_config").document("default").set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "monetization_config/default")
            Result.failure(e)
        }
    }

    suspend fun adminUpdatePayoutStatus(
        request: PayoutRequest,
        newStatus: String,
        adminNote: String?,
    ): Result<Unit> {
        if (newStatus !in listOf("PENDING", "APPROVED", "PAID", "REJECTED")) {
            return Result.failure(IllegalArgumentException("Invalid payout status"))
        }
        return try {
            requireUserId()
            val cleanNote = adminNote?.trim()?.take(300)?.takeIf { it.isNotEmpty() }
            val updateMap = mapOf(
                "status" to newStatus,
                "adminNote" to cleanNote,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null }
            db.collection("payout_requests").document(request.id).update(updateMap).await()

            if (newStatus == "PAID" && request.status != "PAID") {
                try {
                    val walletRef = db.collection("users").document(request.userId)
                        .collection("wallet").document("summary")
                    if (walletRef.get().await().exists()) {
                        walletRef.update(
                            mapOf(
                                "paidOutCents" to FieldValue.increment(request.amountCents),
                                "updatedAt" to FieldValue.serverTimestamp(),
                            )
                        ).await()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Wallet paidOutCents update skipped: ${e.message}")
                }
            }

            val usdText = String.format(java.util.Locale.US, "$%.2f", request.amountCents / 100.0)
            sendInboxNotification(
                targetUserId = request.userId,
                title = "Payout $newStatus",
                body = "$usdText (${request.payoutMethod})${if (cleanNote != null) " • $cleanNote" else ""}",
                type = NotificationType.PAYOUT_UPDATE,
                targetVideoId = null,
            )
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "payout_requests/${request.id}")
            Result.failure(e)
        }
    }

    companion object {
        private const val TAG = "VideoPlusRepo"
        private const val BOOTSTRAP_ADMIN_EMAIL = "adhamdws@gmail.com"
    }
}
