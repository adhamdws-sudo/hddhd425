package com.example.ui.subscriptions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.PhotoPost
import com.example.model.PublicProfile
import com.example.model.Subscription
import com.example.model.VideoItem
import com.example.ui.components.AvatarCircle
import com.example.ui.components.ChannelRowCard
import com.example.ui.components.EmptyVideosIllustration
import com.example.ui.components.PhotoPostCard
import com.example.ui.components.VideoFeedCard
import com.example.ui.i18n.LocalAppStrings

@Composable
fun SubscriptionsScreen(
    currentUserId: String,
    subscriptions: List<Subscription>,
    discoverChannels: List<PublicProfile>,
    allVideos: List<VideoItem>,
    allPhotoPosts: List<PhotoPost>,
    onVideoClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onToggleSubscribe: (PublicProfile, Boolean) -> Unit,
    onMessageChannel: (PublicProfile) -> Unit,
    onTogglePhotoLike: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val subIds = remember(subscriptions) { subscriptions.map { it.channelId }.toSet() }
    val subVideos = remember(allVideos, subIds) { allVideos.filter { it.authorId in subIds } }
    val subPhotos = remember(allPhotoPosts, subIds) { allPhotoPosts.filter { it.authorId in subIds } }
    val otherChannels = remember(discoverChannels, currentUserId) {
        discoverChannels.filter { it.userId != currentUserId }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item(key = "sub_header") {
            Text(
                text = strings.navSubscriptions,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        if (subscriptions.isEmpty()) {
            item(key = "empty_subs") {
                EmptyVideosIllustration(
                    title = strings.navSubscriptions,
                    body = strings.noSubscriptionsYet
                )
            }
        } else {
            item(key = "sub_channels_row") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(subscriptions, key = { it.channelId }) { sub ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clickable { onChannelClick(sub.channelId) }
                        ) {
                            AvatarCircle(sub.channelName, sub.channelAvatarUrl, sizeDp = 56)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = sub.channelName,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            items(subVideos, key = { "sub_vid_${it.id}" }) { video ->
                VideoFeedCard(
                    video = video,
                    onClick = { onVideoClick(video.id) },
                    onChannelClick = { onChannelClick(video.authorId) }
                )
            }

            items(subPhotos, key = { "sub_photo_${it.id}" }) { post ->
                PhotoPostCard(
                    post = post,
                    onChannelClick = { onChannelClick(post.authorId) },
                    onLikeClick = { onTogglePhotoLike(post.id) },
                    onCommentClick = { onChannelClick(post.authorId) }
                )
            }
        }

        if (otherChannels.isNotEmpty()) {
            item(key = "discover_channels_title") {
                Text(
                    text = strings.discoverChannelsTitle,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
            items(otherChannels, key = { "disc_${it.userId}" }) { ch ->
                val isSub = ch.userId in subIds
                ChannelRowCard(
                    channel = ch,
                    currentUserId = currentUserId,
                    isSubscribed = isSub,
                    onChannelClick = { onChannelClick(ch.userId) },
                    onToggleSubscribe = { onToggleSubscribe(ch, isSub) },
                    onMessageClick = { onMessageChannel(ch) }
                )
            }
        }
    }
}
