package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.PhotoPost
import com.example.model.PublicProfile
import com.example.model.VideoItem
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyVideosIllustration
import com.example.ui.components.PhotoPostCard
import com.example.ui.components.VideoFeedCard
import com.example.ui.components.formatCompactCount
import com.example.ui.i18n.LocalAppStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelScreen(
    channelProfile: PublicProfile?,
    channelVideos: List<VideoItem>,
    channelPhotoPosts: List<PhotoPost>,
    currentUserId: String,
    isSubscribed: Boolean,
    onToggleSubscribe: (PublicProfile, Boolean) -> Unit,
    onMessageChannel: (PublicProfile) -> Unit,
    onTogglePhotoLike: (String) -> Unit,
    onVideoClick: (String) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var showPhotosTab by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(channelProfile?.displayName ?: "") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("channel_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (channelProfile != null) {
                item(key = "channel_banner") {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                AvatarCircle(channelProfile.displayName, channelProfile.avatarUrl, sizeDp = 64)
                                Spacer(modifier = Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(channelProfile.displayName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                                    Text("@${channelProfile.username}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
                                    Text(
                                        text = "${formatCompactCount(channelProfile.subscribersCount)} ${strings.subscribersLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (!channelProfile.bio.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(channelProfile.bio, style = MaterialTheme.typography.bodyMedium)
                            }
                            if (channelProfile.userId != currentUserId) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = { onToggleSubscribe(channelProfile, isSubscribed) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (isSubscribed) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primary,
                                            contentColor = if (isSubscribed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onPrimary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (isSubscribed) strings.subscribed else strings.subscribe)
                                    }
                                    OutlinedButton(
                                        onClick = { onMessageChannel(channelProfile) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("channel_message_button")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.Chat, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(strings.messageChannel)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "channel_media_tabs") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !showPhotosTab,
                        onClick = { showPhotosTab = false },
                        label = { Text("${strings.videosTabLabel} (${channelVideos.size})") },
                        modifier = Modifier.testTag("channel_tab_videos")
                    )
                    FilterChip(
                        selected = showPhotosTab,
                        onClick = { showPhotosTab = true },
                        label = { Text("${strings.photosTabLabel} (${channelPhotoPosts.size})") },
                        modifier = Modifier.testTag("channel_tab_photos")
                    )
                }
            }

            if (!showPhotosTab) {
                if (channelVideos.isEmpty()) {
                    item(key = "empty_channel") {
                        EmptyVideosIllustration(title = strings.emptyVideosTitle, body = strings.emptyVideosBody)
                    }
                } else {
                    items(channelVideos, key = { it.id }) { video ->
                        VideoFeedCard(
                            video = video,
                            onClick = { onVideoClick(video.id) },
                            onChannelClick = {}
                        )
                    }
                }
            } else {
                if (channelPhotoPosts.isEmpty()) {
                    item(key = "empty_channel_photos") {
                        EmptyVideosIllustration(title = strings.photosTabLabel, body = strings.emptyVideosBody)
                    }
                } else {
                    items(channelPhotoPosts, key = { it.id }) { post ->
                        PhotoPostCard(
                            post = post,
                            onChannelClick = {},
                            onLikeClick = { onTogglePhotoLike(post.id) },
                            onCommentClick = {}
                        )
                    }
                }
            }
        }
    }
}
