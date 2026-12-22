package com.example

import android.app.KeyguardManager
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.lifecycleScope
import com.example.core.CallSoundEngine
import com.example.core.YamiNotificationHelper
import com.example.data.SocialAndCallRepository
import com.example.model.CallStatus
import com.example.model.CallType
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiBackground
import com.example.ui.theme.YamiEmeraldOnline
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch

class IncomingCallActivity : ComponentActivity() {
    private lateinit var soundEngine: CallSoundEngine
    private var callListener: ListenerRegistration? = null
    private var activeCallId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            )
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )

        soundEngine = CallSoundEngine(this)
        bindCallIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        bindCallIntent(intent)
    }

    private fun bindCallIntent(callIntent: Intent) {
        activeCallId = callIntent.getStringExtra(YamiNotificationHelper.EXTRA_CALL_ID).orEmpty()
        val callerName = callIntent.getStringExtra(YamiNotificationHelper.EXTRA_CALLER_NAME).orEmpty()
            .ifBlank { "Contact Yami" }
        val callTypeRaw = callIntent.getStringExtra(YamiNotificationHelper.EXTRA_CALL_TYPE)
        val isVideo = CallType.fromRaw(callTypeRaw) == CallType.VIDEO
        val isGroup = callIntent.getBooleanExtra(YamiNotificationHelper.EXTRA_IS_GROUP_CALL, false)

        if (activeCallId.isBlank()) {
            finish()
            return
        }

        soundEngine.startRinging(
            scope = lifecycleScope,
            isIncoming = true,
            playTone = true,
            vibrate = true,
        )

        callListener?.remove()
        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        callListener = db.collection("calls").document(activeCallId)
            .addSnapshotListener { snap, _ ->
                val statusRaw = snap?.getString("status")
                if (snap != null && statusRaw != null && statusRaw != CallStatus.RINGING.name) {
                    YamiNotificationHelper.cancelCallNotification(this, activeCallId)
                    soundEngine.stopRinging()
                    finish()
                }
            }

        setContent {
            YamiTheme {
                IncomingCallScreenContent(
                    callerName = callerName,
                    isVideo = isVideo,
                    isGroup = isGroup,
                    onAccept = { acceptCall() },
                    onDecline = { declineCall() },
                )
            }
        }
    }

    private fun acceptCall() {
        soundEngine.stopRinging()
        YamiNotificationHelper.cancelCallNotification(this, activeCallId)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(KeyguardManager::class.java)
            if (km?.isKeyguardLocked == true) {
                runCatching { km.requestDismissKeyguard(this, null) }
            }
        }
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(YamiNotificationHelper.EXTRA_ACCEPT_CALL_ID, activeCallId)
        }
        startActivity(launchIntent)
        finish()
    }

    private fun declineCall() {
        soundEngine.stopRinging()
        YamiNotificationHelper.cancelCallNotification(this, activeCallId)
        val db = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
        val auth = Firebase.auth
        if (auth.currentUser != null) {
            lifecycleScope.launch {
                runCatching {
                    SocialAndCallRepository(db, auth).updateCallStatus(activeCallId, CallStatus.DECLINED)
                }
                finish()
            }
        } else {
            finish()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        callListener?.remove()
        if (::soundEngine.isInitialized) {
            soundEngine.stopRinging()
        }
    }
}

@Composable
private fun IncomingCallScreenContent(
    callerName: String,
    isVideo: Boolean,
    isGroup: Boolean,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
) {
    val primary = MaterialTheme.colorScheme.primary
    val transition = rememberInfiniteTransition(label = "incoming_ring")
    val pulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulse",
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0A1628), YamiBackground, Color(0xFF060B16))
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(28.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    color = primary.copy(alpha = 0.2f),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Rounded.Videocam else Icons.Rounded.Call,
                            contentDescription = null,
                            tint = primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(modifier = Modifier.size(6.dp))
                        Text(
                            text = when {
                                isGroup && isVideo -> "Appel vidéo de groupe entrant"
                                isGroup -> "Appel vocal de groupe entrant"
                                isVideo -> "Appel vidéo entrant"
                                else -> "Appel vocal entrant"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(color = Color.White),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(48.dp))
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .scale(pulse)
                            .clip(CircleShape)
                            .background(primary.copy(alpha = 0.22f)),
                    )
                    YamiAvatar(title = callerName, size = 112.dp)
                }
                Spacer(modifier = Modifier.height(24.dp))
                Text(
                    text = callerName,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Appel Yami en cours...",
                    style = MaterialTheme.typography.bodyMedium.copy(color = YamiTextSecondary),
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(YamiErrorRed)
                            .testTag("incoming_decline_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "Refuser l'appel",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Refuser", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAccept,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(YamiEmeraldOnline)
                            .testTag("incoming_accept_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "Décrocher",
                            tint = Color.White,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Décrocher", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
