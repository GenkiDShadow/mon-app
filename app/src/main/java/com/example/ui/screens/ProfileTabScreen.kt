package com.example.ui.screens

import android.net.Uri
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.auth.signOut
import com.example.model.FriendRequest
import com.example.model.FriendRequestStatus
import com.example.model.UserDirectoryEntry
import com.example.ui.components.PhotoPickerAndCropDialog
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.viewmodel.InboxViewModel

private enum class ProfileFriendsTab(val label: String) {
    FRIENDS("Amis"),
    REQUESTS("Demandes"),
    DISCOVER("Découvrir"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileTabScreen(
    inboxViewModel: InboxViewModel,
    currentUserId: String,
    onOpenSettings: () -> Unit,
    onOpenSuggestions: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val profile by inboxViewModel.currentUserProfile.collectAsStateWithLifecycle()
    val directoryUsers by inboxViewModel.directoryUsers.collectAsStateWithLifecycle()
    val friendRequests by inboxViewModel.friendRequests.collectAsStateWithLifecycle()

    var showEditSheet by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableStateOf(ProfileFriendsTab.FRIENDS) }
    var searchQuery by remember { mutableStateOf("") }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface
    val surfaceElevated = MaterialTheme.colorScheme.surfaceVariant
    val divider = MaterialTheme.colorScheme.outline

    val friendUids = profile?.friendUids.orEmpty()
    val pendingRequests = remember(friendRequests) {
        friendRequests.filter { it.parsedStatus == FriendRequestStatus.PENDING }
    }
    val incomingRequests = remember(pendingRequests, currentUserId) {
        pendingRequests.filter { it.toUid == currentUserId }
    }
    val outgoingRequests = remember(pendingRequests, currentUserId) {
        pendingRequests.filter { it.fromUid == currentUserId }
    }

    val confirmedFriends = remember(directoryUsers, friendUids, searchQuery) {
        val q = searchQuery.trim().lowercase()
        directoryUsers.filter { user ->
            user.uid in friendUids &&
                (q.isEmpty() || user.displayName.lowercase().contains(q) || user.handle.lowercase().contains(q))
        }
    }

    val discoverablePeers = remember(directoryUsers, currentUserId, friendUids, searchQuery) {
        val q = searchQuery.trim().lowercase()
        directoryUsers.filter { user ->
            user.uid != currentUserId &&
                user.uid !in friendUids &&
                (q.isEmpty() || user.displayName.lowercase().contains(q) || user.handle.lowercase().contains(q))
        }
    }

    Scaffold(
        containerColor = bg,
        topBar = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(surface)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Text(
                    text = "Profil",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        color = YamiTextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("profile_settings_button"),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Paramètres", tint = primary)
                }
            }
        },
        modifier = modifier,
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
                    .widthIn(max = 840.dp)
                    .fillMaxSize(),
            ) {
            item(key = "profile_hero_card") {
                Surface(
                    color = surface,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, divider, RoundedCornerShape(24.dp)),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp)
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(
                                            primary.copy(alpha = 0.36f),
                                            primary.copy(alpha = 0.12f),
                                        )
                                    )
                                ),
                        ) {
                            IconButton(
                                onClick = { showEditSheet = true },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(6.dp)
                                    .testTag("profile_edit_button"),
                            ) {
                                Icon(Icons.Rounded.Edit, contentDescription = "Modifier le profil", tint = Color.White)
                            }
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .padding(bottom = 18.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 8.dp)
                                    .clip(CircleShape)
                                    .border(3.dp, surface, CircleShape),
                            ) {
                                YamiAvatar(
                                    title = profile?.displayName ?: "Moi",
                                    photoUrl = profile?.photoUrl,
                                    photoBase64 = profile?.photoBase64,
                                    showOnlineDot = profile?.isEffectivelyOnline() == true,
                                    size = 78.dp,
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = profile?.displayName ?: "Mon profil",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        color = YamiTextPrimary,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                                if (profile?.phoneVerified == true) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Rounded.Verified,
                                        contentDescription = "Compte vérifié",
                                        tint = primary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                            Text(
                                text = profile?.handle ?: "@yami",
                                style = MaterialTheme.typography.bodyMedium.copy(color = primary),
                            )
                            if (!profile?.bio.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = profile?.bio.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                ProfileStatChip(
                                    value = "${friendUids.size}",
                                    label = "Amis",
                                    accent = primary,
                                    surfaceColor = surfaceElevated,
                                    modifier = Modifier.weight(1f),
                                )
                                ProfileStatChip(
                                    value = "${incomingRequests.size}",
                                    label = "Demandes",
                                    accent = if (incomingRequests.isNotEmpty()) YamiEmeraldOnline else YamiTextSecondary,
                                    surfaceColor = surfaceElevated,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "suggestions_entry") {
                Surface(
                    color = surface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, primary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                        .clickable { onOpenSuggestions() }
                        .testTag("profile_suggestions_button"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.18f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lightbulb,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Suggestions & Idées",
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                            )
                            Text(
                                text = "Proposer une amélioration pour Yami",
                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = "Ouvrir les suggestions",
                            tint = primary,
                        )
                    }
                }
            }

            item(key = "friends_tabs") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        ProfileFriendsTab.entries.forEach { tab ->
                            val badgeCount = when (tab) {
                                ProfileFriendsTab.FRIENDS -> friendUids.size
                                ProfileFriendsTab.REQUESTS -> incomingRequests.size + outgoingRequests.size
                                ProfileFriendsTab.DISCOVER -> discoverablePeers.size
                            }
                            FilterChip(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                label = {
                                    Text(
                                        text = if (badgeCount > 0) "${tab.label} ($badgeCount)" else tab.label,
                                        maxLines = 1,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = primary.copy(alpha = 0.22f),
                                    selectedLabelColor = Color.White,
                                ),
                                modifier = Modifier.testTag("profile_tab_${tab.name.lowercase()}"),
                            )
                        }
                    }

                    if (selectedTab != ProfileFriendsTab.REQUESTS) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Rechercher...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            when (selectedTab) {
                ProfileFriendsTab.FRIENDS -> {
                    if (confirmedFriends.isEmpty()) {
                        item {
                            Surface(color = surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(20.dp),
                                ) {
                                    Text(
                                        text = "Aucun ami pour le moment.",
                                        style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    TextButton(onClick = { selectedTab = ProfileFriendsTab.DISCOVER }) {
                                        Text("Découvrir des membres", color = primary)
                                    }
                                }
                            }
                        }
                    } else {
                        items(confirmedFriends, key = { it.uid }) { user ->
                            FriendRowCard(
                                user = user,
                                primary = primary,
                                surface = surface,
                                actionContent = {
                                    IconButton(
                                        onClick = { inboxViewModel.removeFriend(user) },
                                        modifier = Modifier.testTag("remove_friend_${user.uid}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PersonRemove,
                                            contentDescription = "Retirer des amis",
                                            tint = YamiErrorRed,
                                        )
                                    }
                                },
                            )
                        }
                    }
                }

                ProfileFriendsTab.REQUESTS -> {
                    if (incomingRequests.isEmpty() && outgoingRequests.isEmpty()) {
                        item {
                            Surface(color = surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Aucune demande en attente.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    } else {
                        if (incomingRequests.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Demandes reçues (${incomingRequests.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = primary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                            items(incomingRequests, key = { "in_${it.id}" }) { req ->
                                IncomingRequestCard(
                                    request = req,
                                    primary = primary,
                                    surface = surface,
                                    onAccept = { inboxViewModel.acceptFriendRequest(req) },
                                    onDecline = { inboxViewModel.declineFriendRequest(req) },
                                )
                            }
                        }

                        if (outgoingRequests.isNotEmpty()) {
                            item {
                                Text(
                                    text = "Invitations envoyées (${outgoingRequests.size})",
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = YamiTextSecondary,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                            items(outgoingRequests, key = { "out_${it.id}" }) { req ->
                                OutgoingRequestCard(
                                    request = req,
                                    surface = surface,
                                    onCancel = { inboxViewModel.cancelFriendRequest(req) },
                                )
                            }
                        }
                    }
                }

                ProfileFriendsTab.DISCOVER -> {
                    if (discoverablePeers.isEmpty()) {
                        item {
                            Surface(color = surface, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = "Aucun autre profil trouvé.",
                                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                                    modifier = Modifier.padding(20.dp),
                                )
                            }
                        }
                    } else {
                        items(discoverablePeers, key = { it.uid }) { user ->
                            val outgoing = outgoingRequests.firstOrNull { it.toUid == user.uid }
                            val incoming = incomingRequests.firstOrNull { it.fromUid == user.uid }
                            FriendRowCard(
                                user = user,
                                primary = primary,
                                surface = surface,
                                actionContent = {
                                    when {
                                        incoming != null -> {
                                            Button(
                                                onClick = { inboxViewModel.acceptFriendRequest(incoming) },
                                                colors = ButtonDefaults.buttonColors(containerColor = YamiEmeraldOnline),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.testTag("accept_friend_${user.uid}"),
                                            ) {
                                                Icon(Icons.Rounded.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Accepter", color = Color.Black, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        outgoing != null -> {
                                            OutlinedButton(
                                                onClick = { inboxViewModel.cancelFriendRequest(outgoing) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.testTag("pending_friend_${user.uid}"),
                                            ) {
                                                Icon(Icons.Rounded.Schedule, contentDescription = null, tint = YamiTextSecondary, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("En attente", color = YamiTextSecondary)
                                            }
                                        }
                                        else -> {
                                            OutlinedButton(
                                                onClick = { inboxViewModel.sendFriendRequest(user) },
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.testTag("invite_friend_${user.uid}"),
                                            ) {
                                                Icon(Icons.Rounded.PersonAdd, contentDescription = null, tint = primary, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Inviter", color = primary)
                                            }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }

            item(key = "sign_out") {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = { signOut(credentialManager, scope, context) },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("sign_out_button"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = YamiErrorRed)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Se déconnecter", color = YamiErrorRed)
                }
                Spacer(modifier = Modifier.height(20.dp))
            }
        }
        }
    }

    if (showEditSheet) {
        var name by remember(profile) { mutableStateOf(profile?.displayName.orEmpty()) }
        var handle by remember(profile) { mutableStateOf(profile?.handle.orEmpty()) }
        var bio by remember(profile) { mutableStateOf(profile?.bio.orEmpty()) }
        var pickedUri by remember { mutableStateOf<Uri?>(null) }
        var showPhotoCropDialog by remember { mutableStateOf(false) }

        ModalBottomSheet(
            onDismissRequest = { showEditSheet = false },
            containerColor = surface,
            contentColor = YamiTextPrimary,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .align(Alignment.CenterHorizontally)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
            ) {
                Text("Modifier le profil", style = MaterialTheme.typography.titleLarge)
                Spacer(modifier = Modifier.height(14.dp))
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .size(84.dp)
                        .clickable { showPhotoCropDialog = true }
                        .testTag("profile_edit_avatar_picker"),
                ) {
                    if (pickedUri != null) {
                        AsyncImage(
                            model = pickedUri,
                            contentDescription = "Nouvel avatar",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        YamiAvatar(
                            title = name.ifBlank { "Moi" },
                            photoUrl = profile?.photoUrl,
                            photoBase64 = profile?.photoBase64,
                            size = 84.dp,
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(primary),
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = "Changer la photo", tint = Color.White, modifier = Modifier.size(16.dp))
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                OutlinedTextField(value = name, onValueChange = { name = it.take(80) }, label = { Text("Nom") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = handle, onValueChange = { handle = it.take(40) }, label = { Text("Identifiant @pseudo") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(value = bio, onValueChange = { bio = it.take(160) }, label = { Text("Bio") }, maxLines = 2, modifier = Modifier.fillMaxWidth())
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        inboxViewModel.updateMyProfile(context, name, handle, bio, pickedUri) {
                            showEditSheet = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = primary),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("Enregistrer", color = Color.White)
                }
            }
        }

        if (showPhotoCropDialog) {
            PhotoPickerAndCropDialog(
                initialImageBase64 = profile?.photoBase64,
                isCircularCrop = true,
                title = "Photo de profil",
                onDismiss = { showPhotoCropDialog = false },
                onConfirmCroppedUri = { cropped ->
                    pickedUri = cropped
                    showPhotoCropDialog = false
                },
            )
        }
    }
}

@Composable
private fun ProfileStatChip(
    value: String,
    label: String,
    accent: Color,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        color = surfaceColor,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 10.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = accent,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
            )
        }
    }
}

@Composable
private fun FriendRowCard(
    user: UserDirectoryEntry,
    primary: Color,
    surface: Color,
    actionContent: @Composable () -> Unit,
) {
    Surface(
        color = surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            YamiAvatar(
                title = user.displayName,
                photoUrl = user.photoUrl,
                photoBase64 = user.photoBase64,
                showOnlineDot = user.isEffectivelyOnline(),
                size = 46.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = user.handle,
                    style = MaterialTheme.typography.labelSmall.copy(color = primary),
                )
            }
            actionContent()
        }
    }
}

@Composable
private fun IncomingRequestCard(
    request: FriendRequest,
    primary: Color,
    surface: Color,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    Surface(
        color = surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, primary.copy(alpha = 0.35f), RoundedCornerShape(16.dp)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            YamiAvatar(
                title = request.fromName,
                photoUrl = request.fromPhotoUrl,
                photoBase64 = request.fromPhotoBase64,
                size = 44.dp,
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(request.fromName, style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary))
                if (request.fromHandle.isNotBlank()) {
                    Text(request.fromHandle, style = MaterialTheme.typography.labelSmall.copy(color = primary))
                }
            }
            IconButton(onClick = onDecline, modifier = Modifier.testTag("decline_request_${request.id}")) {
                Icon(Icons.Rounded.Close, contentDescription = "Refuser", tint = YamiErrorRed)
            }
            Button(
                onClick = onAccept,
                colors = ButtonDefaults.buttonColors(containerColor = YamiEmeraldOnline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("accept_request_${request.id}"),
            ) {
                Text("Accepter", color = Color.Black, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun OutgoingRequestCard(
    request: FriendRequest,
    surface: Color,
    onCancel: () -> Unit,
) {
    Surface(
        color = surface,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            YamiAvatar(title = request.toName.ifBlank { "Utilisateur" }, size = 42.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(request.toName.ifBlank { "Invitation" }, style = MaterialTheme.typography.titleSmall.copy(color = YamiTextPrimary))
                Text(
                    text = request.toHandle.ifBlank { "En attente de confirmation" },
                    style = MaterialTheme.typography.labelSmall.copy(color = YamiTextSecondary),
                )
            }
            TextButton(onClick = onCancel, modifier = Modifier.testTag("cancel_request_${request.id}")) {
                Text("Annuler", color = YamiErrorRed)
            }
        }
    }
}
