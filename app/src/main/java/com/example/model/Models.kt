package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class VideoPrivacy(val raw: String) {
    PUBLIC("PUBLIC"),
    PRIVATE("PRIVATE"),
    UNLISTED("UNLISTED");

    companion object {
        fun fromRaw(raw: String?): VideoPrivacy =
            entries.firstOrNull { it.raw == raw } ?: PUBLIC
    }
}

enum class VoteType(val raw: String) {
    LIKE("LIKE"),
    DISLIKE("DISLIKE");

    companion object {
        fun fromRaw(raw: String?): VoteType? =
            entries.firstOrNull { it.raw == raw }
    }
}

enum class ThemeModePreference(val raw: String) {
    SYSTEM("SYSTEM"),
    LIGHT("LIGHT"),
    DARK("DARK");

    companion object {
        fun fromRaw(raw: String?): ThemeModePreference =
            entries.firstOrNull { it.raw == raw } ?: SYSTEM
    }
}

enum class NotificationType(val raw: String) {
    NEW_VIDEO("NEW_VIDEO"),
    NEW_PHOTO("NEW_PHOTO"),
    COMMENT("COMMENT"),
    SUBSCRIPTION("SUBSCRIPTION"),
    CHAT_MESSAGE("CHAT_MESSAGE"),
    ADMIN_ANNOUNCEMENT("ADMIN_ANNOUNCEMENT"),
    PAYOUT_UPDATE("PAYOUT_UPDATE");

    companion object {
        fun fromRaw(raw: String?): NotificationType =
            entries.firstOrNull { it.raw == raw } ?: ADMIN_ANNOUNCEMENT
    }
}

enum class PlaybackQualityMode(
    val raw: String,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxBitrate: Int,
) {
    AUTO("AUTO", Int.MAX_VALUE, Int.MAX_VALUE, Int.MAX_VALUE),
    HIGH("HIGH", 1920, 1080, 8_000_000),
    HD_720("HD_720", 1280, 720, 3_500_000),
    MEDIUM("MEDIUM", 854, 480, 1_500_000),
    LOW("LOW", 640, 360, 600_000),
    DATA_SAVER("DATA_SAVER", 426, 240, 280_000);

    companion object {
        fun fromRaw(raw: String?): PlaybackQualityMode =
            entries.firstOrNull { it.raw == raw } ?: AUTO
    }
}

@Keep
@IgnoreExtraProperties
data class PublicProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val username: String = "",
    val bio: String? = null,
    val avatarUrl: String? = null,
    val subscribersCount: Long = 0L,
    val videosCount: Long = 0L,
    val banned: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PrivateAccountInfo(
    @DocumentId val id: String = "",
    val userId: String = "",
    val email: String = "",
    val fcmToken: String? = null,
    val languageCode: String = "ar",
    val themeMode: String = ThemeModePreference.SYSTEM.raw,
    val locationConsent: Boolean = false,
    val blockedUserIds: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoItem(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String? = null,
    val title: String = "",
    val description: String = "",
    val category: String = "general",
    val videoUrl: String = "",
    val thumbnailUrl: String = "",
    val privacy: String = VideoPrivacy.PUBLIC.raw,
    val shortVideo: Boolean = false,
    val durationSec: Long = 0L,
    val viewsCount: Long = 0L,
    val likesCount: Long = 0L,
    val dislikesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val locationLabel: String? = null,
    val qualityLabels: List<String>? = null,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoVote(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoId: String = "",
    val voteType: String = VoteType.LIKE.raw,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoComment(
    @DocumentId val id: String = "",
    val videoId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String? = null,
    val text: String = "",
    val parentCommentId: String? = null,
    val likesCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class SavedVideoRef(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoId: String = "",
    val title: String = "",
    val thumbnailUrl: String? = null,
    val authorName: String = "",
    val durationSec: Long = 0L,
    val shortVideo: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class WatchHistoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val videoId: String = "",
    val title: String = "",
    val thumbnailUrl: String? = null,
    val authorName: String = "",
    val durationSec: Long = 0L,
    val watchedPositionMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class Subscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val channelId: String = "",
    val channelName: String = "",
    val channelAvatarUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppNotification(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val type: String = NotificationType.ADMIN_ANNOUNCEMENT.raw,
    val targetVideoId: String? = null,
    val readFlag: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoCategory(
    @DocumentId val id: String = "",
    val nameAr: String = "",
    val nameEn: String = "",
    val slug: String = "",
    val sortOrder: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class VideoReport(
    @DocumentId val id: String = "",
    val reporterId: String = "",
    val videoId: String = "",
    val videoTitle: String = "",
    val targetUserId: String = "",
    val reason: String = "",
    val details: String? = null,
    val status: String = "PENDING",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AdminAnnouncement(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val title: String = "",
    val message: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class AppCloudConfig(
    @DocumentId val id: String = "",
    val latestVersionCode: Long = 1L,
    val latestVersionName: String = "1.0",
    val updateNotesAr: String = "",
    val updateNotesEn: String = "",
    val downloadUrl: String = "",
    val forceUpdate: Boolean = false,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class MonetizationConfig(
    @DocumentId val id: String = "",
    val ownerEmail: String = "adhamdws@gmail.com",
    val ownerSharePercent: Long = 30L,
    val creatorSharePercent: Long = 55L,
    val viewerSharePercent: Long = 15L,
    val usdPer1000ViewsCents: Long = 100L,
    val viewerPointsPerWatch: Long = 5L,
    val minPayoutCents: Long = 500L,
    val payoutMethodNote: String = "Kuraimi / PayPal / Bank / USDT (adhamdws@gmail.com)",
    val monetizationEnabled: Boolean = true,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class RewardWallet(
    @DocumentId val id: String = "",
    val userId: String = "",
    val watchedCount: Long = 0L,
    val viewerPoints: Long = 0L,
    val bonusEarnedCents: Long = 0L,
    val paidOutCents: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PayoutRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val roleType: String = "CREATOR",
    val amountCents: Long = 0L,
    val payoutMethod: String = "",
    val payoutDestination: String = "",
    val status: String = "PENDING",
    val adminNote: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PhotoPost(
    @DocumentId val id: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String? = null,
    val title: String = "",
    val caption: String = "",
    val category: String = "general",
    val imageUrl: String = "",
    val qualityLabel: String = "1080p HD",
    val privacy: String = VideoPrivacy.PUBLIC.raw,
    val likesCount: Long = 0L,
    val commentsCount: Long = 0L,
    val locationLabel: String? = null,
    val status: String = "ACTIVE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class PhotoPostComment(
    @DocumentId val id: String = "",
    val postId: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val authorAvatarUrl: String? = null,
    val text: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatThread(
    @DocumentId val id: String = "",
    val participantIds: List<String> = emptyList(),
    val participantNames: Map<String, String> = emptyMap(),
    val participantAvatars: Map<String, String> = emptyMap(),
    val lastMessage: String = "",
    val lastSenderId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val chatId: String = "",
    val senderId: String = "",
    val senderName: String = "",
    val senderAvatarUrl: String? = null,
    val participantIds: List<String> = emptyList(),
    val text: String = "",
    val imageUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
