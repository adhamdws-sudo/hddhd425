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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.MonetizationOn
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.MonetizationConfig
import com.example.model.PayoutRequest
import com.example.model.PublicProfile
import com.example.model.RewardWallet
import com.example.model.VideoItem
import com.example.ui.components.formatCompactCount
import com.example.ui.i18n.LocalAppStrings
import java.util.Locale
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EarningsScreen(
    profile: PublicProfile?,
    myVideos: List<VideoItem>,
    allVideos: List<VideoItem>,
    wallet: RewardWallet?,
    config: MonetizationConfig,
    payoutRequests: List<PayoutRequest>,
    isAdmin: Boolean,
    onSubmitPayout: (
        userName: String,
        roleType: String,
        amountCents: Long,
        payoutMethod: String,
        payoutDestination: String,
    ) -> Unit,
    onBack: () -> Unit,
) {
    val strings = LocalAppStrings.current

    val myViews = remember(myVideos) { myVideos.sumOf { it.viewsCount } }
    val creatorEarnedCents = remember(myViews, config) {
        ((myViews.toDouble() * config.usdPer1000ViewsCents / 1000.0) * (config.creatorSharePercent / 100.0)).roundToLong()
    }
    val viewerPoints = wallet?.viewerPoints ?: 0L
    val watchedCount = wallet?.watchedCount ?: 0L
    val viewerEarnedCents = remember(viewerPoints, config) {
        ((viewerPoints / 10.0) * (config.viewerSharePercent / 15.0).coerceAtLeast(0.1)).roundToLong()
    }
    val bonusCents = wallet?.bonusEarnedCents ?: 0L
    val paidOutCents = wallet?.paidOutCents ?: 0L
    val pendingCents = remember(payoutRequests) {
        payoutRequests.filter { it.status == "PENDING" || it.status == "APPROVED" }.sumOf { it.amountCents }
    }

    val platformTotalViews = remember(allVideos) { allVideos.sumOf { it.viewsCount } }
    val ownerShareCents = remember(platformTotalViews, config) {
        ((platformTotalViews.toDouble() * config.usdPer1000ViewsCents / 1000.0) * (config.ownerSharePercent / 100.0)).roundToLong()
    }

    val totalUserEarnedCents = creatorEarnedCents + viewerEarnedCents + bonusCents
    val availableCents = (totalUserEarnedCents - paidOutCents - pendingCents).coerceAtLeast(0L)

    var roleType by remember(isAdmin) { mutableStateOf(if (isAdmin) "OWNER" else "CREATOR") }
    var amountUsdText by remember { mutableStateOf(String.format(Locale.US, "%.2f", config.minPayoutCents / 100.0)) }
    var payoutMethod by remember { mutableStateOf("Kuraimi / PayPal") }
    var payoutDestination by remember { mutableStateOf(if (isAdmin) config.ownerEmail else "") }
    var validationMessage by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(strings.earningsTitle) },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("earnings_back_button")) {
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Balance Hero Card
            item(key = "balance_hero") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.AccountBalanceWallet,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = strings.availableBalanceLabel,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Text(
                            text = formatUsd(availableCents),
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "${strings.paidOutLabel}: ${formatUsd(paidOutCents)} • ${strings.creatorEarningsLabel}: ${formatUsd(creatorEarnedCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            // Creator & Viewer Breakdown Cards
            item(key = "breakdown_row") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.MonetizationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(strings.creatorEarningsLabel, style = MaterialTheme.typography.labelLarge)
                            Text(formatUsd(creatorEarnedCents), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "${formatCompactCount(myViews)} ${strings.viewsLabel} (${config.creatorSharePercent}%)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.weight(1f),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Icon(Icons.Default.Stars, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                            Text(strings.viewerRewardsLabel, style = MaterialTheme.typography.labelLarge)
                            Text("$viewerPoints pts", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                            Text(
                                "$watchedCount ${strings.videosWatchedLabel} • ${formatUsd(viewerEarnedCents)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Transparent Platform Split & Owner Payout Account
            item(key = "owner_split_card") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "${strings.ownerRevenueShareTitle} (${config.ownerSharePercent}% / ${config.creatorSharePercent}% / ${config.viewerSharePercent}%)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = strings.ownerShareCardNote,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isAdmin) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${strings.ownerRevenueShareTitle} (${config.ownerEmail}): ${formatUsd(ownerShareCents)} (${formatCompactCount(platformTotalViews)} ${strings.viewsLabel})",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            // Payout Request Form
            item(key = "payout_form") {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(strings.requestPayoutTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val roles = buildList {
                                add("CREATOR" to strings.creatorEarningsLabel)
                                add("VIEWER" to strings.viewerRewardsLabel)
                                if (isAdmin) add("OWNER" to strings.ownerRevenueShareTitle)
                            }
                            items(roles, key = { it.first }) { (code, label) ->
                                FilterChip(
                                    selected = roleType == code,
                                    onClick = { roleType = code },
                                    label = { Text(label) }
                                )
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Kuraimi Bank", "PayPal", "USDT (TRC20)", "Bank Transfer").forEach { method ->
                                item {
                                    FilterChip(
                                        selected = payoutMethod.equals(method, ignoreCase = true),
                                        onClick = { payoutMethod = method },
                                        label = { Text(method) }
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = amountUsdText,
                            onValueChange = {
                                amountUsdText = it
                                validationMessage = null
                            },
                            label = { Text(strings.payoutAmountUsdLabel) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("earnings_amount_input")
                        )

                        OutlinedTextField(
                            value = payoutMethod,
                            onValueChange = {
                                payoutMethod = it
                                validationMessage = null
                            },
                            label = { Text(strings.payoutMethodLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = payoutDestination,
                            onValueChange = {
                                payoutDestination = it
                                validationMessage = null
                            },
                            label = { Text(strings.payoutDestinationLabel) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("earnings_destination_input")
                        )

                        val msg = validationMessage
                        if (!msg.isNullOrBlank()) {
                            Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                        }

                        Button(
                            onClick = {
                                val parsedUsd = amountUsdText.replace(',', '.').toDoubleOrNull()
                                val cents = ((parsedUsd ?: 0.0) * 100.0).roundToLong()
                                val minCents = config.minPayoutCents.coerceAtLeast(100L)
                                when {
                                    cents < minCents -> {
                                        validationMessage = if (strings.isArabic) {
                                            "الحد الأدنى لطلب السحب هو ${formatUsd(minCents)}"
                                        } else {
                                            "Minimum payout request is ${formatUsd(minCents)}"
                                        }
                                    }
                                    payoutMethod.trim().length < 2 || payoutDestination.trim().length < 3 -> {
                                        validationMessage = if (strings.isArabic) {
                                            "يرجى إدخال وسيلة السحب ورقم الحساب أو البريد"
                                        } else {
                                            "Please provide payout method and destination"
                                        }
                                    }
                                    else -> {
                                        onSubmitPayout(
                                            profile?.displayName ?: "Creator",
                                            roleType,
                                            cents,
                                            payoutMethod.trim(),
                                            payoutDestination.trim(),
                                        )
                                    }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("earnings_submit_payout_button")
                        ) {
                            Text(strings.submitPayoutRequest)
                        }
                    }
                }
            }

            // Payout History
            item(key = "payout_history_header") {
                Text(strings.payoutHistoryTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            if (payoutRequests.isEmpty()) {
                item(key = "no_payouts") {
                    Text(
                        text = strings.noPayoutsYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                items(payoutRequests, key = { it.id }) { req ->
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${formatUsd(req.amountCents)} • ${req.payoutMethod}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "${req.roleType} • ${req.payoutDestination}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                val note = req.adminNote
                                if (!note.isNullOrBlank()) {
                                    Text(note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Surface(
                                color = when (req.status) {
                                    "PAID" -> MaterialTheme.colorScheme.primaryContainer
                                    "APPROVED" -> MaterialTheme.colorScheme.secondaryContainer
                                    "REJECTED" -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = req.status,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatUsd(cents: Long): String {
    return String.format(Locale.US, "$%.2f", cents / 100.0)
}
