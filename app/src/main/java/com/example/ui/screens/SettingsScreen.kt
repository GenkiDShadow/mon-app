package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.ChatBackgroundStyle
import com.example.core.MediaUtils
import com.example.core.YamiAccentTheme
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.chatBackgroundGradient
import com.example.ui.theme.themePreviewPalette
import com.example.ui.viewmodel.SettingsViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val cacheBytes by viewModel.cacheBytes.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()
    val blockedUsers by viewModel.blockedProfiles.collectAsStateWithLifecycle()

    val context = LocalContext.current
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val divider = MaterialTheme.colorScheme.outline

    LaunchedEffect(Unit) {
        viewModel.refreshCacheEstimate()
    }

    Scaffold(
        containerColor = bg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column(modifier = Modifier.fillMaxWidth().background(surface)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Retour", tint = YamiTextPrimary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Paramètres & À propos",
                        style = MaterialTheme.typography.titleLarge.copy(color = YamiTextPrimary, fontWeight = FontWeight.Bold),
                    )
                }
                HorizontalDivider(color = divider, thickness = 0.5.dp)
            }
        },
    ) { innerPadding ->
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .widthIn(max = 760.dp)
                    .fillMaxSize(),
            ) {
            if (!feedbackMessage.isNullOrBlank()) {
                item {
                    Surface(color = primary.copy(alpha = 0.2f), shape = RoundedCornerShape(14.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        ) {
                            Text(feedbackMessage.orEmpty(), color = Color.White, modifier = Modifier.weight(1f))
                            TextButton(onClick = viewModel::clearFeedback) { Text("OK", color = Color.White) }
                        }
                    }
                }
            }

            // 1. Apparence, Thèmes & Fond de conversation
            item {
                SettingsSectionCard(title = "Apparence & Thèmes", icon = Icons.Rounded.Palette) {
                    Text(
                        text = "Choisissez parmi les 8 thèmes de l'application :",
                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        YamiAccentTheme.userSelectable.chunked(2).forEach { pair ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                pair.forEach { theme ->
                                    val preview = themePreviewPalette(theme)
                                    val selected = settings.accentTheme == theme
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(preview.background)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) preview.primary else Color.White.copy(alpha = 0.14f),
                                                shape = RoundedCornerShape(14.dp),
                                            )
                                            .clickable { viewModel.setAccentTheme(theme) }
                                            .padding(10.dp)
                                            .testTag("theme_swatch_${theme.name.lowercase()}"),
                                    ) {
                                        // Mini UI preview showing background, surface card, incoming & outgoing bubbles
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(44.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(preview.surface)
                                                .padding(6.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 44.dp, height = 10.dp)
                                                    .clip(RoundedCornerShape(5.dp))
                                                    .background(Color.White.copy(alpha = 0.24f))
                                                    .align(Alignment.TopStart),
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 56.dp, height = 13.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(
                                                        Brush.horizontalGradient(
                                                            listOf(preview.bubbleEnd, preview.primary)
                                                        )
                                                    )
                                                    .align(Alignment.BottomEnd),
                                            )
                                            if (selected) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .size(20.dp)
                                                        .clip(CircleShape)
                                                        .background(preview.primary)
                                                        .align(Alignment.TopEnd),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Check,
                                                        contentDescription = "Sélectionné",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(13.dp),
                                                    )
                                                }
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = theme.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                color = YamiTextPrimary,
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            maxLines = 1,
                                        )
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = divider.copy(alpha = 0.5f))
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "Fond des conversations :",
                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ChatBackgroundStyle.entries.forEach { bgStyle ->
                            val (topC, botC) = chatBackgroundGradient(bgStyle, bg)
                            val selected = settings.chatBackgroundStyle == bgStyle
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .width(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.setChatBackgroundStyle(bgStyle) }
                                    .padding(vertical = 4.dp, horizontal = 2.dp)
                                    .testTag("chat_bg_swatch_${bgStyle.name.lowercase()}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Brush.verticalGradient(listOf(topC, botC)))
                                        .border(
                                            width = if (selected) 2.5.dp else 1.dp,
                                            color = if (selected) primary else Color.White.copy(alpha = 0.2f),
                                            shape = CircleShape,
                                        ),
                                ) {
                                    if (selected) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Sélectionné",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = bgStyle.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (selected) primary else YamiTextSecondary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    ),
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }

            // 2. Appels & Notifications
            item {
                SettingsSectionCard(title = "Appels & Notifications", icon = Icons.Rounded.NotificationsActive) {
                    SettingsToggleRow(
                        label = "Sonnerie d'appel en direct",
                        subtitle = "Joue la tonalité d'appel entrant et sortant",
                        checked = settings.callRingtoneEnabled,
                        onCheckedChange = viewModel::setCallRingtoneEnabled,
                        tag = "toggle_ringtone",
                    )
                    HorizontalDivider(color = divider.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        label = "Vibration lors des appels entrants",
                        subtitle = "Alerte tactile pendant la sonnerie",
                        checked = settings.callVibrationEnabled,
                        onCheckedChange = viewModel::setCallVibrationEnabled,
                        tag = "toggle_vibration",
                    )
                    HorizontalDivider(color = divider.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        label = "Service & appels en arrière-plan",
                        subtitle = "Actif dès le démarrage avec vérif intelligente 10s (logo noir Yami)",
                        checked = settings.backgroundSyncEnabled,
                        onCheckedChange = viewModel::setBackgroundSyncEnabled,
                        tag = "toggle_background_sync",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("battery_optimization_button"),
                    ) {
                        Text("Autoriser l'exécution sans restriction batterie")
                    }
                }
            }

            // 3. Données & Confidentialité
            item {
                SettingsSectionCard(title = "Données & Confidentialité", icon = Icons.Rounded.Storage) {
                    SettingsToggleRow(
                        label = "Compression cloud intelligente",
                        subtitle = "Optimise photos (≤ 5 Mo) et vidéos (≤ 50 Mo)",
                        checked = settings.autoCompressMedia,
                        onCheckedChange = viewModel::setAutoCompressMedia,
                        tag = "toggle_auto_compress",
                    )
                    HorizontalDivider(color = divider.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        label = "Visible dans l'annuaire",
                        subtitle = "Permet aux autres membres de vous trouver",
                        checked = settings.discoverableInDirectory,
                        onCheckedChange = viewModel::setDiscoverableInDirectory,
                        tag = "toggle_discoverable",
                    )
                    HorizontalDivider(color = divider.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        label = "Statut en ligne visible",
                        subtitle = "Affiche quand vous êtes connecté dans vos échanges",
                        checked = settings.showOnlineStatus,
                        onCheckedChange = viewModel::setShowOnlineStatus,
                        tag = "toggle_show_online_status",
                    )
                    HorizontalDivider(color = divider.copy(alpha = 0.5f))
                    SettingsToggleRow(
                        label = "Confirmations de lecture",
                        subtitle = "Indique à vos contacts que vous avez lu leurs messages",
                        checked = settings.readReceiptsEnabled,
                        onCheckedChange = viewModel::setReadReceiptsEnabled,
                        tag = "toggle_read_receipts",
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Stockage local (cache)", style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary))
                            Text(
                                text = MediaUtils.formatFileSize(cacheBytes),
                                style = MaterialTheme.typography.labelSmall.copy(color = primary),
                            )
                        }
                        OutlinedButton(
                            onClick = viewModel::clearLocalCache,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("clear_cache_button"),
                        ) {
                            Icon(Icons.Rounded.CleaningServices, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Vider le cache", color = primary)
                        }
                    }
                }
            }

            // 3b. Liste noire
            item(key = "blocklist_section") {
                SettingsSectionCard(
                    title = if (blockedUsers.isEmpty()) "Liste noire" else "Liste noire (${blockedUsers.size})",
                    icon = Icons.Rounded.Block,
                ) {
                    if (blockedUsers.isEmpty()) {
                        Text(
                            text = "Aucune personne bloquée pour le moment. Bloquez un contact depuis le menu d'une discussion privée.",
                            style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                            modifier = Modifier.testTag("blocklist_empty_text"),
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            blockedUsers.forEachIndexed { index, entry ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("blocked_user_row_${entry.uid}"),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f).padding(end = 10.dp),
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.error.copy(alpha = 0.16f)),
                                        ) {
                                            Text(
                                                text = entry.displayName.firstOrNull()?.uppercase() ?: "?",
                                                style = MaterialTheme.typography.titleSmall.copy(
                                                    color = MaterialTheme.colorScheme.error,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Text(
                                                text = entry.displayName,
                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                    color = YamiTextPrimary,
                                                    fontWeight = FontWeight.SemiBold,
                                                ),
                                                maxLines = 1,
                                            )
                                            if (entry.handle.isNotBlank()) {
                                                Text(
                                                    text = entry.handle,
                                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                                                    maxLines = 1,
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { viewModel.unblockUser(entry.uid) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("unblock_user_${entry.uid}"),
                                    ) {
                                        Text("Débloquer", color = primary)
                                    }
                                }
                                if (index < blockedUsers.lastIndex) {
                                    HorizontalDivider(color = divider.copy(alpha = 0.45f))
                                }
                            }
                        }
                    }
                }
            }

            // 4. À propos
            item(key = "about_section") {
                SettingsSectionCard(title = "À propos de Yami", icon = Icons.Rounded.Info) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(primary.copy(alpha = 0.2f)),
                        ) {
                            Icon(Icons.Rounded.PersonOutline, contentDescription = null, tint = primary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Créateur : Mamadou Bantayi Barry",
                                style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary, fontWeight = FontWeight.Bold),
                            )
                            Text(
                                text = "Pseudo : Aïzen-sama / Seigneur Yami-D-Uchiwa",
                                style = MaterialTheme.typography.bodySmall.copy(color = primary, fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "Yami — Messagerie, appels en direct, Sekaï et jeux de groupe.",
                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                    )
                }
            }
        }
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(20.dp)),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(color = YamiTextPrimary, fontWeight = FontWeight.Bold),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextPrimary))
            Text(subtitle, style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary))
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
        )
    }
}
