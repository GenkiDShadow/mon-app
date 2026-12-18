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
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PersonOutline
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.MediaUtils
import com.example.core.YamiAccentTheme
import com.example.ui.theme.YamiCoralPrimary
import com.example.ui.theme.YamiCyanPrimary
import com.example.ui.theme.YamiEmeraldPrimary
import com.example.ui.theme.YamiGoldPrimary
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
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

            // 1. Apparence & Couleurs
            item {
                SettingsSectionCard(title = "Apparence & Couleurs", icon = Icons.Rounded.Palette) {
                    Text(
                        text = "Choisissez la couleur principale de l'interface :",
                        style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        YamiAccentTheme.userSelectable.forEach { theme ->
                            val swatchColor = when (theme) {
                                YamiAccentTheme.CYAN -> YamiCyanPrimary
                                YamiAccentTheme.EMERALD -> YamiEmeraldPrimary
                                YamiAccentTheme.GOLD -> YamiGoldPrimary
                                YamiAccentTheme.CORAL -> YamiCoralPrimary
                            }
                            val selected = settings.accentTheme == theme
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { viewModel.setAccentTheme(theme) }
                                    .padding(6.dp)
                                    .testTag("theme_swatch_${theme.name.lowercase()}"),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(if (selected) 3.dp else 0.dp, Color.White, CircleShape),
                                ) {
                                    if (selected) {
                                        Icon(Icons.Rounded.Check, contentDescription = "Sélectionné", tint = Color.White)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = theme.label.substringBefore(" "),
                                    style = MaterialTheme.typography.labelSmall.copy(color = YamiTextPrimary),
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
                        subtitle = "Reçoit les messages, réponses directes et sonneries hors de l'application",
                        checked = settings.backgroundSyncEnabled,
                        onCheckedChange = viewModel::setBackgroundSyncEnabled,
                        tag = "toggle_background_sync",
                    )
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
