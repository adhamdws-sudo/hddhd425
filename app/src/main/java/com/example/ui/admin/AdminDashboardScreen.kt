package com.example.ui.admin

import android.net.Uri
import android.util.Patterns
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.MonetizationConfig
import com.example.model.PayoutRequest
import com.example.model.PublicProfile
import com.example.model.VideoCategory
import com.example.model.VideoItem
import com.example.model.VideoReport
import com.example.ui.components.formatCompactCount
import com.example.ui.i18n.LocalAppStrings
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardScreen(
    videos: List<VideoItem>,
    reports: List<VideoReport>,
    users: List<PublicProfile>,
    categories: List<VideoCategory>,
    monetizationConfig: MonetizationConfig = MonetizationConfig(),
    payoutRequests: List<PayoutRequest> = emptyList(),
    onRemoveVideo: (videoId: String, reportId: String?) -> Unit,
    onDismissReport: (String) -> Unit,
    onSetUserBanned: (String, Boolean) -> Unit,
    onCreateCategory: (String, String, String, Long) -> Unit,
    onBroadcastAnnouncement: (String, String) -> Unit,
    onPublishAppUpdate: (Long, String, String, String, String, Boolean) -> Unit,
    onSaveMonetizationConfig: (MonetizationConfig) -> Unit = {},
    onUpdatePayoutStatus: (PayoutRequest, String, String?) -> Unit = { _, _, _ -> },
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        strings.adminStats,
        strings.adminReports,
        strings.adminUsers,
        strings.adminCategories,
        strings.adminAnnouncements,
        strings.adminAppUpdate,
        strings.adminMonetization,
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.adminDashboard) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("admin_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(padding)
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs.indices.toList()) { idx ->
                    FilterChip(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        label = { Text(tabs[idx]) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        val totalViews = videos.sumOf { it.viewsCount }
                        val pendingReports = reports.count { it.status == "PENDING" }
                        item {
                            StatCard(strings.adminStats, "${videos.size} Videos • ${formatCompactCount(totalViews)} ${strings.viewsLabel}")
                        }
                        item {
                            StatCard(strings.adminUsers, "${users.size} Users • ${users.count { it.banned }} Suspended")
                        }
                        item {
                            StatCard(strings.adminReports, "$pendingReports Pending / ${reports.size} Total")
                        }
                    }
                    1 -> {
                        items(reports, key = { it.id }) { rep ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("${rep.videoTitle} (${rep.status})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text(rep.reason, style = MaterialTheme.typography.bodyMedium)
                                    if (!rep.details.isNullOrBlank()) {
                                        Text(rep.details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                            onClick = { onRemoveVideo(rep.videoId, rep.id) }
                                        ) { Text(strings.removeVideo) }
                                        OutlinedButton(onClick = { onDismissReport(rep.id) }) {
                                            Text(strings.dismissReport)
                                        }
                                    }
                                }
                            }
                        }
                    }
                    2 -> {
                        items(users, key = { it.userId }) { u ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(u.displayName, style = MaterialTheme.typography.titleSmall)
                                        Text("@${u.username} • ${if (u.banned) "Suspended" else "Active"}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Button(
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (u.banned) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error
                                        ),
                                        onClick = { onSetUserBanned(u.userId, !u.banned) }
                                    ) {
                                        Text(if (u.banned) strings.unbanUser else strings.banUser)
                                    }
                                }
                            }
                        }
                    }
                    3 -> {
                        item {
                            var nameAr by remember { mutableStateOf("") }
                            var nameEn by remember { mutableStateOf("") }
                            var slug by remember { mutableStateOf("") }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = nameAr, onValueChange = { nameAr = it }, label = { Text("الاسم بالعربية") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = nameEn, onValueChange = { nameEn = it }, label = { Text("English Name") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = slug, onValueChange = { slug = it }, label = { Text("Slug (e.g. music)") }, modifier = Modifier.fillMaxWidth())
                                    Button(
                                        onClick = {
                                            onCreateCategory(nameAr, nameEn, slug, (categories.size + 1).toLong())
                                            nameAr = ""
                                            nameEn = ""
                                            slug = ""
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(strings.addCategory) }
                                }
                            }
                        }
                        items(categories, key = { it.slug }) { cat ->
                            StatCard("${cat.nameAr} / ${cat.nameEn}", "slug: ${cat.slug}")
                        }
                    }
                    4 -> {
                        item {
                            var title by remember { mutableStateOf("") }
                            var body by remember { mutableStateOf("") }
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text(strings.videoTitleLabel) }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text(strings.videoDescLabel) }, minLines = 3, modifier = Modifier.fillMaxWidth())
                                    Button(
                                        onClick = {
                                            if (title.isNotBlank() && body.isNotBlank()) {
                                                onBroadcastAnnouncement(title, body)
                                                title = ""
                                                body = ""
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(strings.sendAnnouncement) }
                                }
                            }
                        }
                    }
                    5 -> {
                        item {
                            var versionCodeText by remember { mutableStateOf("2") }
                            var versionName by remember { mutableStateOf("1.1.0") }
                            var notesAr by remember { mutableStateOf("") }
                            var notesEn by remember { mutableStateOf("") }
                            var downloadUrl by remember { mutableStateOf("") }
                            var forceUpdate by remember { mutableStateOf(false) }
                            var urlError by remember { mutableStateOf(false) }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = versionCodeText, onValueChange = { versionCodeText = it }, label = { Text("Version Code (int)") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = versionName, onValueChange = { versionName = it }, label = { Text("Version Name") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = notesAr, onValueChange = { notesAr = it }, label = { Text("ملاحظات التحديث") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(value = notesEn, onValueChange = { notesEn = it }, label = { Text("Release Notes (EN)") }, modifier = Modifier.fillMaxWidth())
                                    OutlinedTextField(
                                        value = downloadUrl,
                                        onValueChange = {
                                            downloadUrl = it
                                            urlError = false
                                        },
                                        label = { Text(if (strings.isArabic) "رابط التنزيل الموثوق (HTTPS)" else "Trusted Release URL (HTTPS)") },
                                        placeholder = { Text("https://example.com/video-plus-release.apk") },
                                        isError = urlError,
                                        supportingText = if (urlError) {
                                            { Text(if (strings.isArabic) "يرجى إدخال رابط HTTPS حقيقي وصالح" else "Please enter a valid HTTPS URL") }
                                        } else null,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Force Update")
                                        Switch(checked = forceUpdate, onCheckedChange = { forceUpdate = it })
                                    }
                                    Button(
                                        onClick = {
                                            val code = versionCodeText.toLongOrNull() ?: 2L
                                            val cleanUrl = downloadUrl.trim()
                                            if (isValidReleaseHttpsUrl(cleanUrl)) {
                                                urlError = false
                                                onPublishAppUpdate(code, versionName, notesAr, notesEn, cleanUrl, forceUpdate)
                                            } else {
                                                urlError = true
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(strings.saveChanges) }
                                }
                            }
                        }
                    }
                    6 -> {
                        val totalViews = videos.sumOf { it.viewsCount }
                        val grossCents = (totalViews.toDouble() * monetizationConfig.usdPer1000ViewsCents / 1000.0).roundToLong()
                        val ownerCents = (grossCents * (monetizationConfig.ownerSharePercent / 100.0)).roundToLong()
                        val creatorCents = (grossCents * (monetizationConfig.creatorSharePercent / 100.0)).roundToLong()
                        val viewerCents = (grossCents * (monetizationConfig.viewerSharePercent / 100.0)).roundToLong()

                        item(key = "admin_monetization_summary") {
                            StatCard(
                                title = "${strings.ownerRevenueShareTitle}: ${monetizationConfig.ownerEmail}",
                                value = "Owner: ${String.format(Locale.US, "$%.2f", ownerCents / 100.0)} • Creators: ${String.format(Locale.US, "$%.2f", creatorCents / 100.0)} • Viewers: ${String.format(Locale.US, "$%.2f", viewerCents / 100.0)}"
                            )
                        }

                        item(key = "admin_monetization_form") {
                            var ownerEmail by remember(monetizationConfig) { mutableStateOf(monetizationConfig.ownerEmail) }
                            var ownerShare by remember(monetizationConfig) { mutableStateOf(monetizationConfig.ownerSharePercent.toString()) }
                            var creatorShare by remember(monetizationConfig) { mutableStateOf(monetizationConfig.creatorSharePercent.toString()) }
                            var viewerShare by remember(monetizationConfig) { mutableStateOf(monetizationConfig.viewerSharePercent.toString()) }
                            var rpmCents by remember(monetizationConfig) { mutableStateOf(monetizationConfig.usdPer1000ViewsCents.toString()) }
                            var pointsPerWatch by remember(monetizationConfig) { mutableStateOf(monetizationConfig.viewerPointsPerWatch.toString()) }
                            var minPayoutCents by remember(monetizationConfig) { mutableStateOf(monetizationConfig.minPayoutCents.toString()) }
                            var payoutNote by remember(monetizationConfig) { mutableStateOf(monetizationConfig.payoutMethodNote) }
                            var enabled by remember(monetizationConfig) { mutableStateOf(monetizationConfig.monetizationEnabled) }

                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(value = ownerEmail, onValueChange = { ownerEmail = it }, label = { Text("Owner Email") }, modifier = Modifier.fillMaxWidth())
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = ownerShare, onValueChange = { ownerShare = it }, label = { Text("Owner %") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = creatorShare, onValueChange = { creatorShare = it }, label = { Text("Creator %") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = viewerShare, onValueChange = { viewerShare = it }, label = { Text("Viewer %") }, modifier = Modifier.weight(1f))
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = rpmCents, onValueChange = { rpmCents = it }, label = { Text("Cents/1K Views") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = pointsPerWatch, onValueChange = { pointsPerWatch = it }, label = { Text("Watch Pts") }, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = minPayoutCents, onValueChange = { minPayoutCents = it }, label = { Text("Min Cents") }, modifier = Modifier.weight(1f))
                                    }
                                    OutlinedTextField(value = payoutNote, onValueChange = { payoutNote = it }, label = { Text("Payout Note") }, modifier = Modifier.fillMaxWidth())
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Monetization Enabled")
                                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                                    }
                                    Button(
                                        onClick = {
                                            onSaveMonetizationConfig(
                                                monetizationConfig.copy(
                                                    ownerEmail = ownerEmail.trim(),
                                                    ownerSharePercent = ownerShare.toLongOrNull() ?: 30L,
                                                    creatorSharePercent = creatorShare.toLongOrNull() ?: 55L,
                                                    viewerSharePercent = viewerShare.toLongOrNull() ?: 15L,
                                                    usdPer1000ViewsCents = rpmCents.toLongOrNull() ?: 100L,
                                                    viewerPointsPerWatch = pointsPerWatch.toLongOrNull() ?: 5L,
                                                    minPayoutCents = minPayoutCents.toLongOrNull() ?: 500L,
                                                    payoutMethodNote = payoutNote.trim(),
                                                    monetizationEnabled = enabled,
                                                )
                                            )
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    ) { Text(strings.saveChanges) }
                                }
                            }
                        }

                        items(payoutRequests, key = { it.id }) { req ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                shape = RoundedCornerShape(16.dp)
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "${req.userName} (${req.userEmail}) • ${String.format(Locale.US, "$%.2f", req.amountCents / 100.0)}",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text("${req.roleType} • ${req.payoutMethod}: ${req.payoutDestination}", style = MaterialTheme.typography.bodySmall)
                                    Text("Status: ${req.status}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { onUpdatePayoutStatus(req, "APPROVED", null) }) {
                                            Text(strings.approvePayout)
                                        }
                                        Button(onClick = { onUpdatePayoutStatus(req, "PAID", "Paid by ${monetizationConfig.ownerEmail}") }) {
                                            Text(strings.markPaid)
                                        }
                                        OutlinedButton(
                                            onClick = { onUpdatePayoutStatus(req, "REJECTED", "Needs verification") }
                                        ) {
                                            Text(strings.rejectPayout)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatCard(title: String, value: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

private fun isValidReleaseHttpsUrl(raw: String): Boolean {
    val trimmed = raw.trim()
    if (!trimmed.startsWith("https://", ignoreCase = true) || trimmed.contains("...")) return false
    if (!Patterns.WEB_URL.matcher(trimmed).matches()) return false
    val host = runCatching { Uri.parse(trimmed).host }.getOrNull().orEmpty()
    return host.isNotBlank() && host.contains('.')
}

