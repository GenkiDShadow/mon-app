package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.auth.authStateFlow
import com.example.core.NetworkMonitor
import com.example.core.SettingsPreferences
import com.example.core.VoiceAudioEngine
import com.example.core.YamiAppVisibilityTracker
import com.example.core.YamiBackgroundSyncService
import com.example.core.YamiMessagingService
import com.example.core.YamiNotificationHelper
import com.example.core.YamiUserSettings
import com.example.core.configureAppCheck
import com.example.data.AiChatService
import com.example.data.ChatRepository
import com.example.data.GamesAndAdminRepository
import com.example.data.SocialAndCallRepository
import com.example.model.UiState
import com.example.model.UserDirectoryEntry
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CallOverlayScreen
import com.example.ui.screens.ChatThreadScreen
import com.example.ui.screens.InboxScreen
import com.example.ui.screens.ProfileTabScreen
import com.example.ui.screens.SekaiOnboardingScreen
import com.example.ui.screens.SekaiScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StatusesScreen
import com.example.ui.screens.SuggestionsScreen
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiTheme
import com.example.ui.viewmodel.CallViewModel
import com.example.ui.viewmodel.ChatThreadViewModel
import com.example.ui.viewmodel.GroupGamesViewModel
import com.example.ui.viewmodel.InboxViewModel
import com.example.ui.viewmodel.SekaiViewModel
import com.example.ui.viewmodel.SettingsViewModel
import com.example.ui.viewmodel.StatusesViewModel
import com.example.ui.viewmodel.StickerStockViewModel
import com.example.ui.viewmodel.SuggestionsViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

private const val ROUTE_MAIN = "main"
private const val ROUTE_CHAT = "chat/{conversationId}"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_SUGGESTIONS = "suggestions"

private data class YamiTabItem(
    val label: String,
    val icon: ImageVector,
    val tag: String,
)

private data class InAppMessageBanner(
    val conversationId: String,
    val title: String,
    val preview: String,
)

private val YamiBottomTabs = listOf(
    YamiTabItem("Discussions", Icons.Rounded.ChatBubble, "tab_discussions"),
    YamiTabItem("Statuts", Icons.Rounded.AutoAwesomeMotion, "tab_statuts"),
    YamiTabItem("Sekaï", Icons.Rounded.Public, "tab_sekai"),
    YamiTabItem("Profil", Icons.Rounded.Person, "tab_profil"),
)

class MainActivity : ComponentActivity() {
    private var notificationTargetConvId by mutableStateOf<String?>(null)
    private var notificationAcceptCallId by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)
        YamiNotificationHelper.ensureChannel(this)
        notificationTargetConvId = intent?.getStringExtra(YamiNotificationHelper.EXTRA_CONVERSATION_ID)
        notificationAcceptCallId = intent?.getStringExtra(YamiNotificationHelper.EXTRA_ACCEPT_CALL_ID)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        setContent {
            val context = LocalContext.current
            val auth = Firebase.auth
            val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
            val settingsPrefs = remember(context) { SettingsPreferences(context.applicationContext) }
            val userSettings by settingsPrefs.settingsFlow.collectAsStateWithLifecycle(initialValue = YamiUserSettings())

            val effectiveAccent = if (currentUser == null) com.example.core.YamiAccentTheme.CYAN else userSettings.accentTheme

            YamiTheme(accentTheme = effectiveAccent) {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    AppNavigation(
                        auth = auth,
                        settingsPrefs = settingsPrefs,
                        userSettings = userSettings,
                        pendingNotificationConvId = notificationTargetConvId,
                        pendingAcceptCallId = notificationAcceptCallId,
                        onClearNotificationConvId = { notificationTargetConvId = null },
                        onClearAcceptCallId = { notificationAcceptCallId = null },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(YamiNotificationHelper.EXTRA_CONVERSATION_ID)?.let {
            notificationTargetConvId = it
        }
        intent.getStringExtra(YamiNotificationHelper.EXTRA_ACCEPT_CALL_ID)?.let {
            notificationAcceptCallId = it
        }
    }
}

@Composable
fun AppNavigation(
    auth: FirebaseAuth = Firebase.auth,
    settingsPrefs: SettingsPreferences,
    userSettings: YamiUserSettings,
    pendingNotificationConvId: String?,
    pendingAcceptCallId: String?,
    onClearNotificationConvId: () -> Unit,
    onClearAcceptCallId: () -> Unit,
) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser

    if (user == null) {
        val context = LocalContext.current
        LaunchedEffect(Unit) {
            YamiBackgroundSyncService.stop(context)
            YamiNotificationHelper.cancelBackgroundSyncWatchdog(context)
            YamiNotificationHelper.updateLauncherBadgeCount(context, 0)
        }
        AuthScreen(onAuthSuccess = {})
    } else {
        val uid = user.uid
        val fallbackName = user.displayName?.takeIf { it.isNotBlank() }
            ?: user.email?.substringBefore("@")
            ?: "Moi"
        key(uid) {
            AuthenticatedShell(
                currentUserId = uid,
                verifiedEmail = user.email.orEmpty(),
                fallbackUserName = fallbackName,
                settingsPrefs = settingsPrefs,
                userSettings = userSettings,
                pendingNotificationConvId = pendingNotificationConvId,
                pendingAcceptCallId = pendingAcceptCallId,
                onClearNotificationConvId = onClearNotificationConvId,
                onClearAcceptCallId = onClearAcceptCallId,
            )
        }
    }
}

@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    verifiedEmail: String,
    fallbackUserName: String,
    settingsPrefs: SettingsPreferences,
    userSettings: YamiUserSettings,
    pendingNotificationConvId: String?,
    pendingAcceptCallId: String?,
    onClearNotificationConvId: () -> Unit,
    onClearAcceptCallId: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val navController = rememberNavController()
    val aiChatService = remember { AiChatService() }
    val isOnline by NetworkMonitor.observeIsOnline(context).collectAsStateWithLifecycle(
        initialValue = NetworkMonitor.isOnline(context)
    )

    val inboxViewModel: InboxViewModel = viewModel(
        key = "inbox_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                InboxViewModel(ChatRepository(app), SocialAndCallRepository(db), settingsPrefs, currentUserId)
            }
        },
    )
    val sekaiViewModel: SekaiViewModel = viewModel(
        key = "sekai_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                SekaiViewModel(SocialAndCallRepository(db), aiChatService, currentUserId)
            }
        },
    )
    val statusesViewModel: StatusesViewModel = viewModel(
        key = "statuses_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                StatusesViewModel(SocialAndCallRepository(db), currentUserId)
            }
        },
    )
    val stickerViewModel: StickerStockViewModel = viewModel(
        key = "stickers_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                StickerStockViewModel(SocialAndCallRepository(db), currentUserId)
            }
        },
    )
    val callViewModel: CallViewModel = viewModel(
        key = "call_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val db = FirebaseFirestore.getInstance(app.getString(R.string.firestore_database_id))
                val chatRepo = ChatRepository(app)
                CallViewModel(
                    appContext = app,
                    socialRepo = SocialAndCallRepository(db),
                    currentUserId = currentUserId,
                    settingsFlow = settingsPrefs.settingsFlow,
                    blockedUidsFlow = chatRepo.observeBlockedUids(currentUserId),
                )
            }
        },
    )
    val settingsViewModel: SettingsViewModel = viewModel(
        key = "settings_$currentUserId",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                SettingsViewModel(
                    prefs = SettingsPreferences(app),
                    chatRepo = ChatRepository(app),
                    currentUserId = currentUserId,
                )
            }
        },
    )

    val isProfileSynced by inboxViewModel.isProfileSynced.collectAsStateWithLifecycle()
    val currentUserProfile by inboxViewModel.currentUserProfile.collectAsStateWithLifecycle()
    val directoryUsers by inboxViewModel.directoryUsers.collectAsStateWithLifecycle()
    val friendRequests by inboxViewModel.friendRequests.collectAsStateWithLifecycle()
    val conversationsState by inboxViewModel.conversationsState.collectAsStateWithLifecycle()
    val isBusy by inboxViewModel.isBusy.collectAsStateWithLifecycle()
    val actionError by inboxViewModel.actionError.collectAsStateWithLifecycle()
    val activeCall by callViewModel.activeCall.collectAsStateWithLifecycle()
    val activeGroupCalls by callViewModel.activeGroupCallsByConversation.collectAsStateWithLifecycle()
    val isCallMinimized by callViewModel.isMinimized.collectAsStateWithLifecycle()
    val isCallMuted by callViewModel.isMuted.collectAsStateWithLifecycle()
    val callDurationSeconds by callViewModel.callDurationSeconds.collectAsStateWithLifecycle()
    val callError by callViewModel.callError.collectAsStateWithLifecycle()

    LaunchedEffect(callError, activeCall) {
        if (callError != null && activeCall == null) {
            kotlinx.coroutines.delay(5_000L)
            callViewModel.clearCallError()
        }
    }

    val effectiveName = currentUserProfile?.displayName?.takeIf { it.isNotBlank() } ?: fallbackUserName
    val primary = MaterialTheme.colorScheme.primary
    val bg = MaterialTheme.colorScheme.background
    val surface = MaterialTheme.colorScheme.surface

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(currentUserProfile?.sekaiSetupCompleted) {
        if (currentUserProfile?.sekaiSetupCompleted == true &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        ) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(currentUserId, isProfileSynced, currentUserProfile?.sekaiSetupCompleted) {
        if (isProfileSynced && currentUserProfile?.sekaiSetupCompleted == true) {
            YamiMessagingService.syncCurrentToken(context)
        }
    }

    // Real online presence linked to foreground/background lifecycle + network state
    DisposableEffect(lifecycleOwner, currentUserId, currentUserProfile?.sekaiSetupCompleted) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    YamiAppVisibilityTracker.isAppInForeground = true
                    if (currentUserProfile?.sekaiSetupCompleted == true) {
                        inboxViewModel.setOnlinePresence(NetworkMonitor.isOnline(context))
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    YamiAppVisibilityTracker.isAppInForeground = false
                    if (currentUserProfile?.sekaiSetupCompleted == true) {
                        inboxViewModel.setOnlinePresence(false)
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            YamiAppVisibilityTracker.isAppInForeground = false
            lifecycleOwner.lifecycle.removeObserver(observer)
            inboxViewModel.setOnlinePresence(false)
        }
    }

    LaunchedEffect(currentUserProfile?.sekaiSetupCompleted, userSettings.backgroundSyncEnabled) {
        if (currentUserProfile?.sekaiSetupCompleted == true && userSettings.backgroundSyncEnabled) {
            YamiBackgroundSyncService.start(context)
            YamiNotificationHelper.scheduleBackgroundSyncWatchdog(context)
        } else {
            YamiBackgroundSyncService.stop(context)
            YamiNotificationHelper.cancelBackgroundSyncWatchdog(context)
        }
    }

    LaunchedEffect(currentUserId, isOnline, currentUserProfile?.sekaiSetupCompleted) {
        if (currentUserProfile?.sekaiSetupCompleted == true) {
            inboxViewModel.setOnlinePresence(isOnline)
        }
    }

    val quotaStatus by com.example.core.QuotaGuard.status.collectAsStateWithLifecycle()

    // Incoming message notifications (in-app banner + Android system notification)
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val openConversationId = remember(navBackStackEntry) {
        if (navBackStackEntry?.destination?.route == ROUTE_CHAT) {
            navBackStackEntry?.arguments?.getString("conversationId")
        } else {
            null
        }
    }
    LaunchedEffect(openConversationId) {
        YamiAppVisibilityTracker.openConversationId = openConversationId
        if (!openConversationId.isNullOrBlank()) {
            YamiNotificationHelper.cancelMessageNotification(context, openConversationId)
        }
    }
    val seenMessageTimestamps = remember(currentUserId) { mutableStateMapOf<String, Long>() }
    var hasSeededMessageTimes by remember(currentUserId) { mutableStateOf(false) }
    var activeBanner by remember { mutableStateOf<InAppMessageBanner?>(null) }

    LaunchedEffect(conversationsState, openConversationId, currentUserId) {
        val convs = (conversationsState as? UiState.Success)?.data ?: return@LaunchedEffect
        val totalUnread = com.example.model.computeTotalUnreadCount(convs, currentUserId)
        YamiNotificationHelper.updateLauncherBadgeCount(context, totalUnread)

        if (!hasSeededMessageTimes) {
            val persisted = com.example.core.YamiBackgroundSyncHelper.loadPersistedMessageTimes(context, currentUserId)
            convs.forEach { c ->
                val msgTime = c.lastMessageAt?.toDate()?.time ?: 0L
                val known = maxOf(msgTime, persisted[c.id] ?: 0L)
                seenMessageTimestamps[c.id] = known
            }
            hasSeededMessageTimes = true
            return@LaunchedEffect
        }
        val persisted = com.example.core.YamiBackgroundSyncHelper.loadPersistedMessageTimes(context, currentUserId)
        convs.forEach { conv ->
            val msgTime = conv.lastMessageAt?.toDate()?.time ?: 0L
            val prevTime = maxOf(seenMessageTimestamps[conv.id] ?: 0L, persisted[conv.id] ?: 0L)
            if (msgTime > prevTime) {
                seenMessageTimestamps[conv.id] = msgTime
                com.example.core.YamiBackgroundSyncHelper.markConversationMessageSeen(
                    context,
                    currentUserId,
                    conv.id,
                    msgTime,
                )
                val isFromOther = conv.lastMessageSenderId.isNotBlank() &&
                    conv.lastMessageSenderId != currentUserId
                val isNotViewingThisChat = openConversationId != conv.id
                if (isFromOther && isNotViewingThisChat && conv.lastMessageText.isNotBlank()) {
                    val (senderTitle, previewText) = com.example.core.YamiBackgroundSyncHelper.buildPreview(
                        conv,
                        currentUserId,
                    )
                    activeBanner = InAppMessageBanner(
                        conversationId = conv.id,
                        title = senderTitle,
                        preview = previewText,
                    )
                    YamiNotificationHelper.showIncomingMessageNotification(
                        context = context,
                        conversationId = conv.id,
                        senderName = senderTitle,
                        messagePreview = previewText,
                        unreadCount = conv.unreadCountFor(currentUserId).coerceAtLeast(1),
                    )
                }
            }
        }
    }

    LaunchedEffect(activeBanner) {
        if (activeBanner != null) {
            delay(4500L)
            activeBanner = null
        }
    }

    LaunchedEffect(pendingNotificationConvId, currentUserProfile?.sekaiSetupCompleted) {
        if (!pendingNotificationConvId.isNullOrBlank() &&
            currentUserProfile?.sekaiSetupCompleted == true
        ) {
            navController.navigate("chat/$pendingNotificationConvId") {
                launchSingleTop = true
            }
            onClearNotificationConvId()
        }
    }

    LaunchedEffect(pendingAcceptCallId, currentUserProfile?.sekaiSetupCompleted) {
        if (!pendingAcceptCallId.isNullOrBlank() &&
            currentUserProfile?.sekaiSetupCompleted == true
        ) {
            callViewModel.acceptCallById(pendingAcceptCallId)
            onClearAcceptCallId()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            AnimatedVisibility(visible = !isOnline) {
                Surface(
                    color = Color(0xFF451A03),
                    modifier = Modifier.fillMaxWidth().statusBarsPadding(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudOff,
                            contentDescription = null,
                            tint = Color(0xFFFBBF24),
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Hors ligne — vos messages enregistrés restent lisibles",
                            style = MaterialTheme.typography.labelSmall.copy(color = Color(0xFFFDE68A)),
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !isProfileSynced -> {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            CircularProgressIndicator(color = primary)
                        }
                    }

                    currentUserProfile?.sekaiSetupCompleted != true -> {
                        SekaiOnboardingScreen(
                            existingProfile = currentUserProfile,
                            verifiedEmail = verifiedEmail,
                            isBusy = isBusy,
                            errorMessage = actionError,
                            onSubmit = { firstName, lastName, handle, bio, photoUri ->
                                inboxViewModel.clearError()
                                inboxViewModel.completeSekaiOnboarding(
                                    context = context,
                                    firstName = firstName,
                                    lastName = lastName,
                                    handle = handle,
                                    bio = bio,
                                    pickedPhotoUri = photoUri,
                                    onDone = {},
                                )
                            },
                        )
                    }

                    else -> {
                        NavHost(
                            navController = navController,
                            startDestination = ROUTE_MAIN,
                            enterTransition = { slideInHorizontally { it } },
                            exitTransition = { slideOutHorizontally { -it / 3 } },
                            popEnterTransition = { slideInHorizontally { -it / 3 } },
                            popExitTransition = { slideOutHorizontally { it } },
                        ) {
                            composable(route = ROUTE_MAIN) {
                                var selectedTab by rememberSaveable { mutableIntStateOf(0) }

                                BackHandler(enabled = selectedTab != 0) {
                                    selectedTab = 0
                                }

                                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                    val useNavigationRail = maxWidth >= 600.dp

                                    Scaffold(
                                        containerColor = bg,
                                        contentWindowInsets = WindowInsets.safeDrawing,
                                        bottomBar = {
                                            if (!useNavigationRail) {
                                                NavigationBar(
                                                    containerColor = surface,
                                                    windowInsets = WindowInsets.navigationBars,
                                                ) {
                                                    YamiBottomTabs.forEachIndexed { index, item ->
                                                        val isSelected = selectedTab == index
                                                        NavigationBarItem(
                                                            selected = isSelected,
                                                            onClick = { selectedTab = index },
                                                            icon = {
                                                                Icon(
                                                                    imageVector = item.icon,
                                                                    contentDescription = item.label,
                                                                )
                                                            },
                                                            label = {
                                                                Text(
                                                                    text = item.label,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            },
                                                            colors = NavigationBarItemDefaults.colors(
                                                                selectedIconColor = primary,
                                                                selectedTextColor = primary,
                                                                indicatorColor = primary.copy(alpha = 0.16f),
                                                                unselectedIconColor = YamiTextSecondary,
                                                                unselectedTextColor = YamiTextSecondary,
                                                            ),
                                                            modifier = Modifier.testTag(item.tag),
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                    ) { innerPadding ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .padding(innerPadding),
                                        ) {
                                            if (useNavigationRail) {
                                                NavigationRail(
                                                    containerColor = surface,
                                                    modifier = Modifier.fillMaxHeight(),
                                                ) {
                                                    Spacer(modifier = Modifier.height(12.dp))
                                                    YamiBottomTabs.forEachIndexed { index, item ->
                                                        val isSelected = selectedTab == index
                                                        NavigationRailItem(
                                                            selected = isSelected,
                                                            onClick = { selectedTab = index },
                                                            icon = {
                                                                Icon(
                                                                    imageVector = item.icon,
                                                                    contentDescription = item.label,
                                                                )
                                                            },
                                                            label = {
                                                                Text(
                                                                    text = item.label,
                                                                    maxLines = 1,
                                                                    overflow = TextOverflow.Ellipsis,
                                                                )
                                                            },
                                                            colors = NavigationRailItemDefaults.colors(
                                                                selectedIconColor = primary,
                                                                selectedTextColor = primary,
                                                                indicatorColor = primary.copy(alpha = 0.16f),
                                                                unselectedIconColor = YamiTextSecondary,
                                                                unselectedTextColor = YamiTextSecondary,
                                                            ),
                                                            modifier = Modifier.testTag(item.tag),
                                                        )
                                                    }
                                                }
                                            }

                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .fillMaxHeight(),
                                            ) {
                                                when (selectedTab) {
                                                    0 -> InboxScreen(
                                                        viewModel = inboxViewModel,
                                                        currentUserId = currentUserId,
                                                        onOpenConversation = { conversationId ->
                                                            navController.navigate("chat/$conversationId") {
                                                                launchSingleTop = true
                                                            }
                                                        },
                                                        onStartCall = { peerUid, peerName, peerPhoto, convId, callType ->
                                                            val caller = currentUserProfile ?: UserDirectoryEntry(
                                                                uid = currentUserId,
                                                                displayName = effectiveName,
                                                            )
                                                            callViewModel.startOutgoingCall(
                                                                caller = caller,
                                                                calleeUid = peerUid,
                                                                calleeName = peerName,
                                                                calleePhotoUrl = peerPhoto,
                                                                conversationId = convId,
                                                                callType = callType,
                                                            )
                                                        },
                                                        onStartGroupCall = { conversation, callType ->
                                                            val caller = currentUserProfile ?: UserDirectoryEntry(
                                                                uid = currentUserId,
                                                                displayName = effectiveName,
                                                            )
                                                            callViewModel.startGroupCall(
                                                                caller = caller,
                                                                conversation = conversation,
                                                                directoryUsers = directoryUsers,
                                                                callType = callType,
                                                            )
                                                        },
                                                        onOpenSettings = {
                                                            navController.navigate(ROUTE_SETTINGS) {
                                                                launchSingleTop = true
                                                            }
                                                        },
                                                        onOpenProfileTab = { selectedTab = 3 },
                                                    )

                                                    1 -> StatusesScreen(
                                                        viewModel = statusesViewModel,
                                                        currentUserProfile = currentUserProfile,
                                                        directoryUsers = directoryUsers,
                                                        currentUserId = currentUserId,
                                                        readReceiptsEnabled = userSettings.readReceiptsEnabled,
                                                        onOpenFriendsManager = { selectedTab = 3 },
                                                        onReplyPrivately = { status, replyText ->
                                                            val peer = directoryUsers.firstOrNull { it.uid == status.authorUid }
                                                                ?: UserDirectoryEntry(
                                                                    uid = status.authorUid,
                                                                    displayName = status.authorName,
                                                                    handle = status.authorHandle,
                                                                    photoUrl = status.authorPhotoUrl,
                                                                    photoBase64 = status.authorPhotoBase64,
                                                                )
                                                            inboxViewModel.replyToStatusInPrivateChat(
                                                                peer = peer,
                                                                statusPreview = status.text.ifBlank { "📷 Photo" },
                                                                replyText = replyText,
                                                            ) { convId ->
                                                                navController.navigate("chat/$convId") {
                                                                    launchSingleTop = true
                                                                }
                                                            }
                                                        },
                                                    )

                                                    2 -> SekaiScreen(
                                                        viewModel = sekaiViewModel,
                                                        stickerViewModel = stickerViewModel,
                                                        currentUserProfile = currentUserProfile,
                                                        directoryUsers = directoryUsers,
                                                        currentUserId = currentUserId,
                                                    )

                                                    3 -> ProfileTabScreen(
                                                        inboxViewModel = inboxViewModel,
                                                        currentUserId = currentUserId,
                                                        onOpenSettings = {
                                                            navController.navigate(ROUTE_SETTINGS) {
                                                                launchSingleTop = true
                                                            }
                                                        },
                                                        onOpenSuggestions = {
                                                            navController.navigate(ROUTE_SUGGESTIONS) {
                                                                launchSingleTop = true
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            composable(
                                route = ROUTE_CHAT,
                                arguments = listOf(navArgument("conversationId") { type = NavType.StringType }),
                            ) { backStackEntry ->
                                val conversationId = backStackEntry.arguments?.getString("conversationId").orEmpty()
                                val chatViewModel: ChatThreadViewModel = viewModel(
                                    key = "chat_${currentUserId}_$conversationId",
                                    factory = viewModelFactory {
                                        initializer {
                                            val app = checkNotNull(this[APPLICATION_KEY])
                                            val db = FirebaseFirestore.getInstance(
                                                app.getString(R.string.firestore_database_id)
                                            )
                                            ChatThreadViewModel(
                                                repository = ChatRepository(app),
                                                socialRepo = SocialAndCallRepository(db),
                                                aiChatService = aiChatService,
                                                voiceEngine = VoiceAudioEngine(app),
                                                conversationId = conversationId,
                                                currentUserId = currentUserId,
                                            )
                                        }
                                    },
                                )
                                val groupGamesViewModel: GroupGamesViewModel = viewModel(
                                    key = "games_${currentUserId}_$conversationId",
                                    factory = viewModelFactory {
                                        initializer {
                                            val app = checkNotNull(this[APPLICATION_KEY])
                                            val db = FirebaseFirestore.getInstance(
                                                app.getString(R.string.firestore_database_id)
                                            )
                                            GroupGamesViewModel(
                                                repo = GamesAndAdminRepository(db),
                                                conversationId = conversationId,
                                                currentUserId = currentUserId,
                                            )
                                        }
                                    },
                                )

                                ChatThreadScreen(
                                    viewModel = chatViewModel,
                                    stickerViewModel = stickerViewModel,
                                    groupGamesViewModel = groupGamesViewModel,
                                    currentUserId = currentUserId,
                                    currentUserName = effectiveName,
                                    currentUserProfile = currentUserProfile,
                                    friendRequests = friendRequests,
                                    readReceiptsEnabled = userSettings.readReceiptsEnabled,
                                    chatBackgroundStyle = userSettings.chatBackgroundStyle,
                                    onChangeChatBackground = { style ->
                                        settingsViewModel.setChatBackgroundStyle(style)
                                    },
                                    activeGroupCall = activeGroupCalls[conversationId],
                                    onStartCall = { peerUid, peerName, peerPhoto, convId, callType ->
                                        val caller = currentUserProfile ?: UserDirectoryEntry(
                                            uid = currentUserId,
                                            displayName = effectiveName,
                                        )
                                        callViewModel.startOutgoingCall(
                                            caller = caller,
                                            calleeUid = peerUid,
                                            calleeName = peerName,
                                            calleePhotoUrl = peerPhoto,
                                            conversationId = convId,
                                            callType = callType,
                                        )
                                    },
                                    onStartGroupCall = { conversation, users, callType ->
                                        val caller = currentUserProfile ?: UserDirectoryEntry(
                                            uid = currentUserId,
                                            displayName = effectiveName,
                                        )
                                        callViewModel.startGroupCall(
                                            caller = caller,
                                            conversation = conversation,
                                            directoryUsers = users,
                                            callType = callType,
                                        )
                                    },
                                    onJoinActiveGroupCall = { callSession ->
                                        callViewModel.joinExistingGroupCall(callSession)
                                    },
                                    onSendFriendRequest = inboxViewModel::sendFriendRequest,
                                    onAcceptFriendRequest = inboxViewModel::acceptFriendRequest,
                                    onDeclineFriendRequest = inboxViewModel::declineFriendRequest,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(route = ROUTE_SETTINGS) {
                                SettingsScreen(
                                    viewModel = settingsViewModel,
                                    onBack = { navController.popBackStack() },
                                )
                            }

                            composable(route = ROUTE_SUGGESTIONS) {
                                val suggestionsViewModel: SuggestionsViewModel = viewModel(
                                    key = "suggestions_$currentUserId",
                                    factory = viewModelFactory {
                                        initializer {
                                            val app = checkNotNull(this[APPLICATION_KEY])
                                            val db = FirebaseFirestore.getInstance(
                                                app.getString(R.string.firestore_database_id)
                                            )
                                            SuggestionsViewModel(
                                                repo = GamesAndAdminRepository(db),
                                                aiChatService = aiChatService,
                                                currentUserId = currentUserId,
                                                verifiedEmail = verifiedEmail,
                                            )
                                        }
                                    },
                                )
                                SuggestionsScreen(
                                    viewModel = suggestionsViewModel,
                                    currentUserName = effectiveName,
                                    onBack = { navController.popBackStack() },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Global Quota Fallback Banner (manual Retry button, zero retry loops)
        AnimatedVisibility(
            visible = quotaStatus.isFirestorePaused,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .zIndex(12f),
        ) {
            val scope = androidx.compose.runtime.rememberCoroutineScope()
            Surface(
                color = Color(0xFF3B1E12),
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .fillMaxWidth()
                    .border(1.dp, Color(0xFFF59E0B).copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                    .testTag("quota_fallback_banner"),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = Color(0xFFFBBF24),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = quotaStatus.firestoreMessage ?: com.example.core.QuotaGuard.DEFAULT_FIRESTORE_MESSAGE,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = Color(0xFFFEF3C7),
                            fontWeight = FontWeight.Medium,
                        ),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    androidx.compose.material3.TextButton(
                        onClick = {
                            com.example.core.QuotaGuard.resetAll()
                            ChatRepository.clearSharedListeners()
                            SocialAndCallRepository.clearSharedListeners()
                            scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                com.example.core.YamiBackgroundSyncHelper.runOneShotSync(
                                    context.applicationContext,
                                    currentUserId,
                                )
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("quota_retry_button"),
                    ) {
                        Text(
                            text = "Réessayer",
                            color = Color(0xFFFDE68A),
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
            }
        }

        // In-App Floating Message Banner
        AnimatedVisibility(
            visible = activeBanner != null && (activeCall == null || isCallMinimized),
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .zIndex(10f),
        ) {
            activeBanner?.let { banner ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .widthIn(max = 520.dp)
                        .fillMaxWidth()
                        .border(1.dp, primary.copy(alpha = 0.6f), RoundedCornerShape(18.dp))
                        .clickable {
                            activeBanner = null
                            navController.navigate("chat/${banner.conversationId}") {
                                launchSingleTop = true
                            }
                        }
                        .testTag("in_app_message_banner"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(primary.copy(alpha = 0.2f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = banner.title,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = banner.preview,
                                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = { activeBanner = null },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Fermer",
                                tint = YamiTextSecondary,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        activeCall?.let { call ->
            if (!isCallMinimized) {
                CallOverlayScreen(
                    call = call,
                    viewModel = callViewModel,
                    currentUserId = currentUserId,
                )
            } else {
                val peerLabel = when {
                    call.isGroupCall -> call.conversationTitle.ifBlank { "Appel de groupe" }
                    call.callerUid == currentUserId -> call.calleeName
                    else -> call.callerName
                }.ifBlank { "Appel Yami" }
                val timerText = if (callDurationSeconds > 0L) {
                    String.format(Locale.FRANCE, "%02d:%02d", callDurationSeconds / 60L, callDurationSeconds % 60L)
                } else {
                    "Appel en cours..."
                }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(24.dp),
                    shadowElevation = 12.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 16.dp, vertical = 92.dp)
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .border(1.5.dp, primary.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                        .clickable { callViewModel.setMinimized(false) }
                        .zIndex(12f)
                        .testTag("floating_call_pill"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(com.example.ui.theme.YamiEmeraldOnline.copy(alpha = 0.2f)),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = "Revenir à l'appel",
                                tint = com.example.ui.theme.YamiEmeraldOnline,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = peerLabel,
                                style = MaterialTheme.typography.titleSmall.copy(
                                    color = YamiTextPrimary,
                                    fontWeight = FontWeight.Bold,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$timerText • Toucher pour agrandir",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = com.example.ui.theme.YamiEmeraldOnline,
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        IconButton(
                            onClick = callViewModel::toggleMute,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = if (isCallMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                                contentDescription = "Micro",
                                tint = if (isCallMuted) com.example.ui.theme.YamiErrorRed else YamiTextPrimary,
                            )
                        }
                        IconButton(
                            onClick = callViewModel::declineOrHangUp,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(com.example.ui.theme.YamiErrorRed),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CallEnd,
                                contentDescription = "Raccrocher",
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = callError != null && activeCall == null,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .zIndex(14f),
        ) {
            callError?.let { message ->
                Surface(
                    color = com.example.ui.theme.YamiErrorRed.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(16.dp),
                    shadowElevation = 8.dp,
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .fillMaxWidth()
                        .testTag("call_error_banner"),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "Erreur d'appel",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = message,
                            style = MaterialTheme.typography.bodySmall.copy(
                                color = Color.White,
                                fontWeight = FontWeight.Medium,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(
                            onClick = callViewModel::clearCallError,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Fermer le message d'erreur",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
