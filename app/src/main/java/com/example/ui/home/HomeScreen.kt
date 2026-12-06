package com.example.ui.home

import android.content.Intent
import android.net.Uri
import android.util.Patterns
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.model.AdminAnnouncement
import com.example.model.AppCloudConfig
import com.example.model.PhotoPost
import com.example.model.PhotoPostComment
import com.example.model.PublicProfile
import com.example.model.Subscription
import com.example.model.UiState
import com.example.model.VideoCategory
import com.example.model.VideoItem
import com.example.ui.FeedContentFilter
import com.example.ui.FeedFilterMode
import com.example.ui.components.AvatarCircle
import com.example.ui.components.ChannelRowCard
import com.example.ui.components.EmptyVideosIllustration
import com.example.ui.components.PhotoPostCard
import com.example.ui.components.ShortPreviewCard
import com.example.ui.components.VideoFeedCard
import com.example.ui.i18n.LocalAppStrings

@Composable
fun HomeScreen(
    currentUserId: String,
    videosState: UiState<List<VideoItem>>,
    photoPosts: List<PhotoPost>,
    discoverChannels: List<PublicProfile>,
    subscriptions: List<Subscription>,
    categories: List<VideoCategory>,
    announcements: List<AdminAnnouncement>,
    cloudConfig: AppCloudConfig?,
    searchQuery: String,
    selectedCategory: String,
    feedMode: FeedFilterMode,
    contentFilter: FeedContentFilter,
    blockedUserIds: Set<String>,
    unreadNotificationsCount: Int,
    hasMorePages: Boolean,
    activePhotoComments: List<PhotoPostComment>,
    onSearchChange: (String) -> Unit,
    onCategorySelected: (String) -> Unit,
    onFeedModeSelected: (FeedFilterMode) -> Unit,
    onContentFilterSelected: (FeedContentFilter) -> Unit,
    onLoadMore: () -> Unit,
    onVideoClick: (String) -> Unit,
    onShortClick: (String) -> Unit,
    onChannelClick: (String) -> Unit,
    onToggleSubscribe: (PublicProfile, Boolean) -> Unit,
    onMessageChannel: (PublicProfile) -> Unit,
    onTogglePhotoLike: (String) -> Unit,
    onOpenPhotoComments: (String?) -> Unit,
    onAddPhotoComment: (PhotoPost, String) -> Unit,
    onOpenChats: () -> Unit,
    onNotificationsClick: () -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var searchExpanded by remember { mutableStateOf(false) }
    var activePhotoForComments by remember { mutableStateOf<PhotoPost?>(null) }
    var commentDraft by remember { mutableStateOf("") }

    val defaultCategories = remember(strings.isArabic) {
        listOf(
            VideoCategory(id = "tech", nameAr = "تقنية", nameEn = "Tech", slug = "tech", sortOrder = 1),
            VideoCategory(id = "gaming", nameAr = "ألعاب", nameEn = "Gaming", slug = "gaming", sortOrder = 2),
            VideoCategory(id = "education", nameAr = "تعليم", nameEn = "Education", slug = "education", sortOrder = 3),
            VideoCategory(id = "sports", nameAr = "رياضة", nameEn = "Sports", slug = "sports", sortOrder = 4),
            VideoCategory(id = "general", nameAr = "منوعات", nameEn = "General", slug = "general", sortOrder = 5),
        )
    }
    val effectiveCategories = remember(categories, defaultCategories) {
        if (categories.isNotEmpty()) categories else defaultCategories
    }
    val subscribedChannelIds = remember(subscriptions) { subscriptions.map { it.channelId }.toSet() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Modern YouTube-inspired Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(width = 38.dp, height = 28.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = strings.appName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onOpenChats,
                    modifier = Modifier.testTag("home_chats_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Chat,
                        contentDescription = strings.navChats
                    )
                }
                IconButton(
                    onClick = { searchExpanded = !searchExpanded },
                    modifier = Modifier.testTag("home_search_toggle")
                ) {
                    Icon(
                        imageVector = if (searchExpanded) Icons.Default.Close else Icons.Default.Search,
                        contentDescription = strings.searchHint
                    )
                }
                IconButton(
                    onClick = onNotificationsClick,
                    modifier = Modifier.testTag("home_notifications_button")
                ) {
                    BadgedBox(
                        badge = {
                            if (unreadNotificationsCount > 0) {
                                Badge { Text(unreadNotificationsCount.coerceAtMost(99).toString()) }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Default.Notifications,
                            contentDescription = strings.notifications
                        )
                    }
                }
            }
        }

        if (searchExpanded) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = onSearchChange,
                placeholder = { Text(strings.searchHint) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { onSearchChange("") }) {
                            Icon(Icons.Default.Close, contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .testTag("home_search_input")
            )
        }

        // Content Type Filter Chips (All / Videos / Photos / Channels)
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                FilterChip(
                    selected = contentFilter == FeedContentFilter.ALL,
                    onClick = { onContentFilterSelected(FeedContentFilter.ALL) },
                    label = { Text(strings.filterAllContent) },
                    modifier = Modifier.testTag("content_filter_all")
                )
            }
            item {
                FilterChip(
                    selected = contentFilter == FeedContentFilter.VIDEOS,
                    onClick = { onContentFilterSelected(FeedContentFilter.VIDEOS) },
                    label = { Text(strings.filterVideos) },
                    modifier = Modifier.testTag("content_filter_videos")
                )
            }
            item {
                FilterChip(
                    selected = contentFilter == FeedContentFilter.PHOTOS,
                    onClick = { onContentFilterSelected(FeedContentFilter.PHOTOS) },
                    label = { Text(strings.filterPhotos) },
                    modifier = Modifier.testTag("content_filter_photos")
                )
            }
            item {
                FilterChip(
                    selected = contentFilter == FeedContentFilter.CHANNELS,
                    onClick = { onContentFilterSelected(FeedContentFilter.CHANNELS) },
                    label = { Text(strings.filterChannels) },
                    modifier = Modifier.testTag("content_filter_channels")
                )
            }
        }

        // Category Chips (shown when browsing videos/photos)
        if (contentFilter != FeedContentFilter.CHANNELS) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == "all",
                        onClick = { onCategorySelected("all") },
                        label = { Text(strings.allCategories) },
                        modifier = Modifier.testTag("cat_chip_all")
                    )
                }
                items(effectiveCategories, key = { it.slug }) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat.slug,
                        onClick = { onCategorySelected(cat.slug) },
                        label = { Text(if (strings.isArabic) cat.nameAr else cat.nameEn) },
                        modifier = Modifier.testTag("cat_chip_${cat.slug}")
                    )
                }
            }

            // Feed Sorting Mode Chips (Latest / Most Viewed / Recommended)
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = feedMode == FeedFilterMode.LATEST,
                        onClick = { onFeedModeSelected(FeedFilterMode.LATEST) },
                        label = { Text(strings.feedLatest) },
                        modifier = Modifier.testTag("feed_mode_latest")
                    )
                }
                item {
                    FilterChip(
                        selected = feedMode == FeedFilterMode.MOST_VIEWED,
                        onClick = { onFeedModeSelected(FeedFilterMode.MOST_VIEWED) },
                        label = { Text(strings.feedMostViewed) },
                        modifier = Modifier.testTag("feed_mode_most_viewed")
                    )
                }
                item {
                    FilterChip(
                        selected = feedMode == FeedFilterMode.RECOMMENDED,
                        onClick = { onFeedModeSelected(FeedFilterMode.RECOMMENDED) },
                        label = { Text(strings.feedRecommended) },
                        modifier = Modifier.testTag("feed_mode_recommended")
                    )
                }
            }
        }

        when (videosState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = videosState.message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
            }
            is UiState.Success -> {
                val q = searchQuery.trim().lowercase()

                val filteredVideos = remember(videosState.data, blockedUserIds, selectedCategory, q, feedMode) {
                    val base = videosState.data.filter { v ->
                        v.authorId !in blockedUserIds &&
                            (selectedCategory == "all" || v.category == selectedCategory) &&
                            (q.isEmpty() || v.title.lowercase().contains(q) || v.authorName.lowercase().contains(q) || v.description.lowercase().contains(q))
                    }
                    when (feedMode) {
                        FeedFilterMode.LATEST -> base.sortedByDescending { it.createdAt?.seconds ?: 0L }
                        FeedFilterMode.MOST_VIEWED -> base.sortedByDescending { it.viewsCount }
                        FeedFilterMode.RECOMMENDED -> base.sortedByDescending { (it.likesCount * 3L) + it.viewsCount + (it.commentsCount * 2L) }
                    }
                }
                val shortsList = remember(filteredVideos) { filteredVideos.filter { it.shortVideo } }
                val standardList = remember(filteredVideos) { filteredVideos.filter { !it.shortVideo } }

                val filteredPhotos = remember(photoPosts, blockedUserIds, selectedCategory, q, feedMode) {
                    val base = photoPosts.filter { p ->
                        p.authorId !in blockedUserIds &&
                            (selectedCategory == "all" || p.category == selectedCategory) &&
                            (q.isEmpty() || p.title.lowercase().contains(q) || p.authorName.lowercase().contains(q) || p.caption.lowercase().contains(q))
                    }
                    when (feedMode) {
                        FeedFilterMode.LATEST -> base.sortedByDescending { it.createdAt?.seconds ?: 0L }
                        FeedFilterMode.MOST_VIEWED, FeedFilterMode.RECOMMENDED -> base.sortedByDescending { it.likesCount + it.commentsCount }
                    }
                }

                val filteredChannels = remember(discoverChannels, blockedUserIds, q) {
                    discoverChannels.filter { ch ->
                        ch.userId !in blockedUserIds &&
                            (q.isEmpty() || ch.displayName.lowercase().contains(q) || ch.username.lowercase().contains(q))
                    }
                }

                val showChannels = contentFilter == FeedContentFilter.CHANNELS || (q.isNotEmpty() && filteredChannels.isNotEmpty())
                val showVideos = contentFilter == FeedContentFilter.ALL || contentFilter == FeedContentFilter.VIDEOS
                val showPhotos = contentFilter == FeedContentFilter.ALL || contentFilter == FeedContentFilter.PHOTOS

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.CenterHorizontally)
                        .testTag("home_feed_lazy_column"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cloud APK Update Banner
                    val validDownloadUrl = isValidHttpsUrl(cloudConfig?.downloadUrl.orEmpty())
                    if (cloudConfig != null && cloudConfig.latestVersionCode > BuildConfig.VERSION_CODE && validDownloadUrl) {
                        item(key = "cloud_update_banner", contentType = "banner") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${strings.updateAvailableTitle} (${cloudConfig.latestVersionName})",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        val notes = if (strings.isArabic) cloudConfig.updateNotesAr else cloudConfig.updateNotesEn
                                        if (notes.isNotBlank()) {
                                            Text(
                                                text = notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = {
                                            val cleanUrl = cloudConfig.downloadUrl.trim()
                                            if (isValidHttpsUrl(cleanUrl)) {
                                                runCatching {
                                                    val uri = Uri.parse(cleanUrl)
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
                                                }
                                            }
                                        }
                                    ) {
                                        Text(strings.updateNow)
                                    }
                                }
                            }
                        }
                    }

                    // Active Admin Announcement Banner
                    announcements.firstOrNull()?.let { ann ->
                        item(key = "announcement_${ann.id}", contentType = "announcement") {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Campaign,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = ann.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = ann.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Matching / Directory Channels
                    if (showChannels && filteredChannels.isNotEmpty()) {
                        item(key = "channels_header", contentType = "section_header") {
                            Text(
                                text = strings.matchingChannels,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(filteredChannels, key = { "ch_${it.userId}" }, contentType = { "channel_row" }) { ch ->
                            val isSub = ch.userId in subscribedChannelIds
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

                    // Shorts Shelf
                    if (showVideos && shortsList.isNotEmpty()) {
                        item(key = "shorts_shelf", contentType = "shorts_shelf") {
                            Column {
                                Text(
                                    text = strings.shortsShelf,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(bottom = 10.dp)
                                )
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(shortsList, key = { it.id }, contentType = { "short_card" }) { shortItem ->
                                        ShortPreviewCard(
                                            video = shortItem,
                                            onClick = { onShortClick(shortItem.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Videos Feed
                    if (showVideos && standardList.isNotEmpty()) {
                        items(
                            items = standardList,
                            key = { "vid_${it.id}" },
                            contentType = { "video_card" }
                        ) { video ->
                            VideoFeedCard(
                                video = video,
                                onClick = { onVideoClick(video.id) },
                                onChannelClick = { onChannelClick(video.authorId) }
                            )
                        }
                    }

                    // Photo Posts Feed
                    if (showPhotos && filteredPhotos.isNotEmpty()) {
                        item(key = "photos_section_header", contentType = "section_header") {
                            Text(
                                text = strings.matchingPhotos,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        items(
                            items = filteredPhotos,
                            key = { "photo_${it.id}" },
                            contentType = { "photo_card" }
                        ) { post ->
                            PhotoPostCard(
                                post = post,
                                onChannelClick = { onChannelClick(post.authorId) },
                                onLikeClick = { onTogglePhotoLike(post.id) },
                                onCommentClick = {
                                    onOpenPhotoComments(post.id)
                                    activePhotoForComments = post
                                }
                            )
                        }
                    }

                    val nothingShown = (!showVideos || (standardList.isEmpty() && shortsList.isEmpty())) &&
                        (!showPhotos || filteredPhotos.isEmpty()) &&
                        (!showChannels || filteredChannels.isEmpty())

                    if (nothingShown) {
                        item(key = "empty_feed", contentType = "empty_state") {
                            EmptyVideosIllustration(
                                title = strings.emptyVideosTitle,
                                body = strings.emptyVideosBody
                            )
                        }
                    } else if (showVideos && hasMorePages && filteredVideos.isNotEmpty()) {
                        item(key = "load_more_btn", contentType = "load_more") {
                            OutlinedButton(
                                onClick = onLoadMore,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("home_load_more_button")
                            ) {
                                Text(strings.loadMore)
                            }
                        }
                    }
                }
            }
        }
    }

    // Photo Post Comments Dialog
    val photoTarget = activePhotoForComments
    if (photoTarget != null) {
        AlertDialog(
            onDismissRequest = {
                activePhotoForComments = null
                onOpenPhotoComments(null)
            },
            title = { Text("${strings.commentsTitle} • ${photoTarget.title}", maxLines = 1) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (activePhotoComments.isEmpty()) {
                        Text(
                            text = strings.addCommentHint,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 240.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(activePhotoComments, key = { it.id }) { cmt ->
                                Row(verticalAlignment = Alignment.Top) {
                                    AvatarCircle(cmt.authorName, cmt.authorAvatarUrl, sizeDp = 28)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(cmt.authorName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                        Text(cmt.text, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = commentDraft,
                        onValueChange = { commentDraft = it },
                        placeholder = { Text(strings.addCommentHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = commentDraft.isNotBlank(),
                    onClick = {
                        onAddPhotoComment(photoTarget, commentDraft)
                        commentDraft = ""
                    }
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.post)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        activePhotoForComments = null
                        onOpenPhotoComments(null)
                    }
                ) { Text(strings.cancel) }
            }
        )
    }
}

private fun isValidHttpsUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true) || trimmed.contains("...")) return false
    if (!Patterns.WEB_URL.matcher(trimmed).matches()) return false
    val host = runCatching { Uri.parse(trimmed).host }.getOrNull().orEmpty()
    return host.isNotBlank() && host.contains('.')
}
