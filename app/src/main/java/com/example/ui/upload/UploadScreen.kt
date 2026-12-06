package com.example.ui.upload

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.location.Geocoder
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.data.UploadProgressState
import com.example.model.PlaybackQualityMode
import com.example.model.VideoCategory
import com.example.model.VideoPrivacy
import com.example.ui.components.formatDuration
import com.example.ui.i18n.LocalAppStrings
import com.google.android.gms.location.LocationServices
import kotlinx.coroutines.delay
import java.util.Locale

@Composable
fun UploadScreen(
    recordedVideoUri: Uri?,
    categories: List<VideoCategory>,
    uploadState: UploadProgressState,
    locationConsentGranted: Boolean,
    initialDraftTitle: String = "",
    initialDraftDescription: String = "",
    initialDraftCategory: String = "general",
    onSaveDraft: (String, String, String) -> Unit = { _, _, _ -> },
    onGrantLocationConsent: (Boolean) -> Unit,
    onOpenCameraRecorder: () -> Unit,
    onPublish: (
        videoUri: Uri,
        thumbnailUri: Uri?,
        title: String,
        description: String,
        category: String,
        privacy: VideoPrivacy,
        shortVideo: Boolean,
        durationSec: Long,
        locationLabel: String?,
        qualityLabels: List<String>,
    ) -> Unit,
    onPublishCloudUrl: (
        videoUrl: String,
        thumbnailUrl: String?,
        title: String,
        description: String,
        category: String,
        privacy: VideoPrivacy,
        shortVideo: Boolean,
        durationSec: Long,
        locationLabel: String?,
        qualityLabels: List<String>,
    ) -> Unit = { _, _, _, _, _, _, _, _, _, _ -> },
    onPublishPhoto: (
        imageUri: Uri?,
        capturedBitmap: Bitmap?,
        directImageUrl: String?,
        title: String,
        caption: String,
        category: String,
        privacy: VideoPrivacy,
        qualityMode: PlaybackQualityMode,
        locationLabel: String?,
    ) -> Unit = { _, _, _, _, _, _, _, _, _ -> },
    onCancelUpload: () -> Unit,
    onResetUploadState: () -> Unit,
    onWatchPublished: (String) -> Unit,
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    var isPhotoMode by remember { mutableStateOf(false) }
    var useCloudUrlMode by remember { mutableStateOf(false) }
    var cloudVideoUrl by remember { mutableStateOf("") }
    var cloudThumbnailUrl by remember { mutableStateOf("") }
    var selectedVideoUri by remember { mutableStateOf<Uri?>(null) }
    var selectedThumbnailUri by remember { mutableStateOf<Uri?>(null) }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var capturedPhotoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var cloudPhotoUrl by remember { mutableStateOf("") }

    var title by remember { mutableStateOf(initialDraftTitle) }
    var description by remember { mutableStateOf(initialDraftDescription) }
    var selectedCategory by remember { mutableStateOf(initialDraftCategory.ifBlank { "general" }) }
    var privacy by remember { mutableStateOf(VideoPrivacy.PUBLIC) }
    var selectedQualityTier by remember { mutableStateOf(PlaybackQualityMode.HIGH) }
    var isShortVideo by remember { mutableStateOf(false) }
    var detectedDurationSec by remember { mutableLongStateOf(0L) }
    var attachLocation by remember { mutableStateOf(false) }
    var locationLabel by remember { mutableStateOf<String?>(null) }
    var showLocationConsentDialog by remember { mutableStateOf(false) }
    var draftApplied by remember { mutableStateOf(initialDraftTitle.isNotEmpty() || initialDraftDescription.isNotEmpty()) }

    LaunchedEffect(initialDraftTitle, initialDraftDescription, initialDraftCategory) {
        if (!draftApplied && title.isBlank() && description.isBlank() && (initialDraftTitle.isNotBlank() || initialDraftDescription.isNotBlank())) {
            title = initialDraftTitle
            description = initialDraftDescription
            selectedCategory = initialDraftCategory.ifBlank { "general" }
            draftApplied = true
        }
    }

    LaunchedEffect(title, description, selectedCategory) {
        if (title.isNotBlank() || description.isNotBlank()) {
            delay(400L)
            onSaveDraft(title, description, selectedCategory)
        }
    }

    LaunchedEffect(recordedVideoUri) {
        if (recordedVideoUri != null) {
            isPhotoMode = false
            useCloudUrlMode = false
            selectedVideoUri = recordedVideoUri
        }
    }

    LaunchedEffect(selectedVideoUri) {
        val uri = selectedVideoUri ?: return@LaunchedEffect
        try {
            val retriever = MediaMetadataRetriever()
            retriever.setDataSource(context, uri)
            val durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            retriever.release()
            detectedDurationSec = (durMs / 1000L).coerceAtLeast(1L)
            if (detectedDurationSec in 1L..60L) {
                isShortVideo = true
            }
        } catch (_: Exception) {
            detectedDurationSec = 0L
        }
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) selectedVideoUri = uri }
    )

    val thumbnailPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> if (uri != null) selectedThumbnailUri = uri }
    )

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                selectedPhotoUri = uri
                capturedPhotoBitmap = null
            }
        }
    )

    val takePhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview(),
        onResult = { bmp ->
            if (bmp != null) {
                capturedPhotoBitmap = bmp
                selectedPhotoUri = null
            }
        }
    )

    val cameraPhotoPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) takePhotoLauncher.launch(null)
        }
    )

    @SuppressLint("MissingPermission")
    fun fetchCoarseLocation() {
        val client = LocationServices.getFusedLocationProviderClient(context)
        client.lastLocation.addOnSuccessListener { loc ->
            if (loc != null) {
                try {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(loc.latitude, loc.longitude, 1)
                    val addr = addresses?.firstOrNull()
                    locationLabel = listOfNotNull(addr?.locality, addr?.countryName)
                        .joinToString(", ")
                        .ifBlank { "${String.format(Locale.US, "%.2f", loc.latitude)}, ${String.format(Locale.US, "%.2f", loc.longitude)}" }
                } catch (_: Exception) {
                    locationLabel = "${String.format(Locale.US, "%.2f", loc.latitude)}, ${String.format(Locale.US, "%.2f", loc.longitude)}"
                }
            }
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            if (granted) {
                attachLocation = true
                fetchCoarseLocation()
            } else {
                attachLocation = false
            }
        }
    )

    val defaultCategories = remember(strings.isArabic) {
        listOf(
            VideoCategory(id = "tech", nameAr = "تقنية", nameEn = "Tech", slug = "tech"),
            VideoCategory(id = "gaming", nameAr = "ألعاب", nameEn = "Gaming", slug = "gaming"),
            VideoCategory(id = "education", nameAr = "تعليم", nameEn = "Education", slug = "education"),
            VideoCategory(id = "sports", nameAr = "رياضة", nameEn = "Sports", slug = "sports"),
            VideoCategory(id = "general", nameAr = "منوعات", nameEn = "General", slug = "general"),
        )
    }
    val effectiveCategories = if (categories.isNotEmpty()) categories else defaultCategories

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = strings.uploadTitle,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )

        // Primary Content Type Switch: Video vs Cloud Photo Post
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FilterChip(
                selected = !isPhotoMode,
                onClick = {
                    isPhotoMode = false
                    onResetUploadState()
                },
                leadingIcon = { Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text(strings.publishTypeVideo) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("upload_type_video")
            )
            FilterChip(
                selected = isPhotoMode,
                onClick = {
                    isPhotoMode = true
                    onResetUploadState()
                },
                leadingIcon = { Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text(strings.publishTypePhoto) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("upload_type_photo")
            )
        }

        // Source Toggle: Device / Camera vs Direct Cloud Link (HTTPS)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = !useCloudUrlMode,
                onClick = { useCloudUrlMode = false },
                leadingIcon = { Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text(strings.uploadSourceDevice) },
                modifier = Modifier.testTag("upload_mode_device")
            )
            FilterChip(
                selected = useCloudUrlMode,
                onClick = { useCloudUrlMode = true },
                leadingIcon = { Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text(strings.uploadSourceCloudUrl) },
                modifier = Modifier.testTag("upload_mode_cloud_url")
            )
        }

        if (!isPhotoMode) {
            // VIDEO UPLOAD INPUTS
            if (!useCloudUrlMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            videoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_pick_video_button")
                    ) {
                        Icon(Icons.Default.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pickVideoFromDevice, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onOpenCameraRecorder,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_record_video_button")
                    ) {
                        Icon(Icons.Default.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.recordVideoCamera, maxLines = 1)
                    }
                }

                if (selectedVideoUri != null) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${selectedVideoUri?.lastPathSegment ?: "video.mp4"} • ${formatDuration(detectedDurationSec)}",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            TextButton(onClick = { selectedVideoUri = null }) {
                                Text(strings.cancel)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            thumbnailPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.testTag("upload_pick_thumbnail_button")
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pickThumbnail)
                    }
                    if (selectedThumbnailUri != null) {
                        AsyncImage(
                            model = selectedThumbnailUri,
                            contentDescription = strings.pickThumbnail,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(width = 88.dp, height = 50.dp)
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = cloudVideoUrl,
                    onValueChange = { cloudVideoUrl = it },
                    label = { Text(strings.cloudVideoUrlLabel) },
                    placeholder = { Text("https://commondatastorage.googleapis.com/.../video.mp4") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_cloud_video_url_input")
                )
                OutlinedTextField(
                    value = cloudThumbnailUrl,
                    onValueChange = { cloudThumbnailUrl = it },
                    label = { Text(strings.cloudThumbnailUrlLabel) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_cloud_thumbnail_url_input")
                )
            }
        } else {
            // PHOTO POST INPUTS
            if (!useCloudUrlMode) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_pick_photo_button")
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.pickPhotoFromDevice, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                            if (hasCam) {
                                takePhotoLauncher.launch(null)
                            } else {
                                cameraPhotoPermissionLauncher.launch(Manifest.permission.CAMERA)
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("upload_take_photo_button")
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.takePhotoCamera, maxLines = 1)
                    }
                }

                val bmpPreview = capturedPhotoBitmap
                if (bmpPreview != null) {
                    Image(
                        bitmap = bmpPreview.asImageBitmap(),
                        contentDescription = strings.publishTypePhoto,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else if (selectedPhotoUri != null) {
                    AsyncImage(
                        model = selectedPhotoUri,
                        contentDescription = strings.publishTypePhoto,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(210.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            } else {
                OutlinedTextField(
                    value = cloudPhotoUrl,
                    onValueChange = { cloudPhotoUrl = it },
                    label = { Text(strings.cloudPhotoUrlLabel) },
                    placeholder = { Text("https://images.unsplash.com/...") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upload_cloud_photo_url_input")
                )
            }
        }

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text(if (isPhotoMode) strings.photoTitleLabel else strings.videoTitleLabel) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("upload_title_input")
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text(if (isPhotoMode) strings.photoCaptionLabel else strings.videoDescLabel) },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("upload_description_input")
        )

        Text(strings.categoryLabel, style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(effectiveCategories, key = { it.slug }) { cat ->
                FilterChip(
                    selected = selectedCategory == cat.slug,
                    onClick = { selectedCategory = cat.slug },
                    label = { Text(if (strings.isArabic) cat.nameAr else cat.nameEn) }
                )
            }
        }

        Text(strings.privacyLabel, style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = privacy == VideoPrivacy.PUBLIC,
                onClick = { privacy = VideoPrivacy.PUBLIC },
                label = { Text(strings.privacyPublic) }
            )
            FilterChip(
                selected = privacy == VideoPrivacy.UNLISTED,
                onClick = { privacy = VideoPrivacy.UNLISTED },
                label = { Text(strings.privacyUnlisted) }
            )
            FilterChip(
                selected = privacy == VideoPrivacy.PRIVATE,
                onClick = { privacy = VideoPrivacy.PRIVATE },
                label = { Text(strings.privacyPrivate) }
            )
        }

        Text(strings.uploadQualityModeLabel, style = MaterialTheme.typography.titleSmall)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val uploadQualityOptions = listOf(
                PlaybackQualityMode.HIGH to strings.qualityHigh,
                PlaybackQualityMode.HD_720 to strings.qualityHd720,
                PlaybackQualityMode.MEDIUM to strings.qualityMedium,
                PlaybackQualityMode.LOW to strings.qualityLow,
                PlaybackQualityMode.DATA_SAVER to strings.qualityDataSaver,
            )
            items(uploadQualityOptions, key = { it.first.raw }) { (mode, label) ->
                FilterChip(
                    selected = selectedQualityTier == mode,
                    onClick = { selectedQualityTier = mode },
                    label = { Text(label) }
                )
            }
        }
        Text(
            text = strings.draftRestoredHint,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!isPhotoMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(strings.markAsShort, style = MaterialTheme.typography.bodyLarge)
                Switch(
                    checked = isShortVideo,
                    onCheckedChange = { isShortVideo = it },
                    modifier = Modifier.testTag("upload_short_switch")
                )
            }
        }

        // Optional Coarse Location with Explicit Consent
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.attachLocationOptional, style = MaterialTheme.typography.bodyLarge)
                }
                if (!locationLabel.isNullOrBlank() && attachLocation) {
                    Text(
                        text = locationLabel ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }
            Switch(
                checked = attachLocation,
                onCheckedChange = { checked ->
                    if (!checked) {
                        attachLocation = false
                        locationLabel = null
                    } else if (!locationConsentGranted) {
                        showLocationConsentDialog = true
                    } else {
                        val hasPerm = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (hasPerm) {
                            attachLocation = true
                            fetchCoarseLocation()
                        } else {
                            locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                        }
                    }
                },
                modifier = Modifier.testTag("upload_location_switch")
            )
        }

        // Upload Progress / Error / Success Card
        if (uploadState.isUploading) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "${strings.uploadingProgress} ${(uploadState.progressFraction * 100).toInt()}%",
                        style = MaterialTheme.typography.titleSmall
                    )
                    LinearProgressIndicator(
                        progress = { uploadState.progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = onCancelUpload,
                        modifier = Modifier.testTag("upload_cancel_button")
                    ) {
                        Text(strings.cancelUpload)
                    }
                }
            }
        } else if (!uploadState.errorMessage.isNullOrBlank()) {
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(uploadState.errorMessage, color = MaterialTheme.colorScheme.onErrorContainer)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = strings.storageSetupHint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        } else if (!uploadState.publishedVideoId.isNullOrBlank()) {
            val publishedId = uploadState.publishedVideoId
            val isPhotoResult = publishedId.startsWith("img_")
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (isPhotoResult) strings.photoPublishedSuccess else strings.publishSuccessTitle,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Button(
                        onClick = {
                            onResetUploadState()
                            if (!isPhotoResult) {
                                onWatchPublished(publishedId)
                            }
                        },
                        modifier = Modifier.testTag("upload_watch_published_button")
                    ) {
                        Text(if (isPhotoResult) strings.confirm else strings.watchPublishedVideo)
                    }
                }
            }
        }

        val canPublish = !uploadState.isUploading &&
            title.trim().length >= 2 &&
            if (isPhotoMode) {
                if (useCloudUrlMode) cloudPhotoUrl.trim().startsWith("https://", ignoreCase = true)
                else selectedPhotoUri != null || capturedPhotoBitmap != null
            } else {
                if (useCloudUrlMode) cloudVideoUrl.trim().startsWith("https://", ignoreCase = true)
                else selectedVideoUri != null
            }

        val qualityLabelsToPublish = when (selectedQualityTier) {
            PlaybackQualityMode.HIGH -> listOf("1080p", "720p", "480p", "360p", "Data Saver")
            PlaybackQualityMode.HD_720 -> listOf("720p HD", "480p", "360p", "Data Saver")
            PlaybackQualityMode.MEDIUM -> listOf("480p", "360p", "Data Saver")
            PlaybackQualityMode.LOW -> listOf("360p", "Data Saver")
            PlaybackQualityMode.DATA_SAVER -> listOf("Data Saver 240p", "360p")
            PlaybackQualityMode.AUTO -> listOf("Auto", "1080p", "720p", "480p")
        }

        Button(
            onClick = {
                if (title.trim().length < 2) return@Button
                if (isPhotoMode) {
                    onPublishPhoto(
                        if (useCloudUrlMode) null else selectedPhotoUri,
                        if (useCloudUrlMode) null else capturedPhotoBitmap,
                        if (useCloudUrlMode) cloudPhotoUrl.trim() else null,
                        title,
                        description,
                        selectedCategory,
                        privacy,
                        selectedQualityTier,
                        if (attachLocation) locationLabel else null,
                    )
                } else if (useCloudUrlMode) {
                    onPublishCloudUrl(
                        cloudVideoUrl.trim(),
                        cloudThumbnailUrl.trim().ifBlank { null },
                        title,
                        description,
                        selectedCategory,
                        privacy,
                        isShortVideo,
                        detectedDurationSec,
                        if (attachLocation) locationLabel else null,
                        qualityLabelsToPublish,
                    )
                } else {
                    val uri = selectedVideoUri ?: return@Button
                    onPublish(
                        uri,
                        selectedThumbnailUri,
                        title,
                        description,
                        selectedCategory,
                        privacy,
                        isShortVideo,
                        detectedDurationSec,
                        if (attachLocation) locationLabel else null,
                        qualityLabelsToPublish,
                    )
                }
            },
            enabled = canPublish,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .testTag("upload_publish_button")
        ) {
            Icon(Icons.Default.CloudUpload, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isPhotoMode) strings.publishPhoto else strings.publishVideo,
                style = MaterialTheme.typography.labelLarge
            )
        }
    }

    if (showLocationConsentDialog) {
        AlertDialog(
            onDismissRequest = { showLocationConsentDialog = false },
            title = { Text(strings.locationConsentTitle) },
            text = { Text(strings.locationConsentBody) },
            confirmButton = {
                Button(onClick = {
                    showLocationConsentDialog = false
                    onGrantLocationConsent(true)
                    locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                }) { Text(strings.confirm) }
            },
            dismissButton = {
                TextButton(onClick = { showLocationConsentDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
