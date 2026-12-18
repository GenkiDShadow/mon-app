package com.example.ui.screens

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.UserDirectoryEntry
import com.example.ui.components.PhotoPickerAndCropDialog
import com.example.ui.components.YamiAvatar
import com.example.ui.theme.YamiBackground
import com.example.ui.theme.YamiCyanPrimary
import com.example.ui.theme.YamiDivider
import com.example.ui.theme.YamiEmeraldPrimary
import com.example.ui.theme.YamiErrorRed
import com.example.ui.theme.YamiSurface
import com.example.ui.theme.YamiTextPrimary
import com.example.ui.theme.YamiTextSecondary
import com.example.ui.theme.YamiVioletAi

@Composable
fun SekaiOnboardingScreen(
    existingProfile: UserDirectoryEntry?,
    verifiedEmail: String,
    isBusy: Boolean,
    errorMessage: String?,
    onSubmit: (firstName: String, lastName: String, handle: String, bio: String, photoUri: Uri?) -> Unit,
) {
    val defaultParts = remember(existingProfile?.displayName) {
        existingProfile?.displayName.orEmpty().trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    }
    var firstName by remember(existingProfile?.uid) {
        mutableStateOf(existingProfile?.firstName ?: defaultParts.firstOrNull().orEmpty())
    }
    var lastName by remember(existingProfile?.uid) {
        mutableStateOf(existingProfile?.lastName ?: defaultParts.drop(1).joinToString(" "))
    }
    var handle by remember(existingProfile?.uid) {
        mutableStateOf(existingProfile?.handle.orEmpty().ifBlank { "@yami" })
    }
    var bio by remember(existingProfile?.uid) {
        mutableStateOf(existingProfile?.bio.orEmpty())
    }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var showPhotoCropDialog by remember { mutableStateOf(false) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = YamiCyanPrimary,
        unfocusedBorderColor = YamiDivider,
        focusedContainerColor = YamiSurface,
        unfocusedContainerColor = YamiSurface,
        focusedTextColor = YamiTextPrimary,
        unfocusedTextColor = YamiTextPrimary,
        disabledTextColor = YamiTextSecondary,
        disabledBorderColor = YamiDivider,
        disabledContainerColor = YamiSurface,
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(YamiBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(20.dp),
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = "Finaliser votre compte",
                style = MaterialTheme.typography.headlineSmall.copy(
                    color = YamiTextPrimary,
                    fontWeight = FontWeight.Bold,
                ),
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Complétez vos informations pour accéder à Yami.",
                style = MaterialTheme.typography.bodySmall.copy(color = YamiTextSecondary),
                textAlign = TextAlign.Center,
            )

            Spacer(modifier = Modifier.height(18.dp))

            Box(
                modifier = Modifier
                    .size(96.dp)
                    .clickable { showPhotoCropDialog = true }
                    .testTag("onboarding_avatar_picker"),
            ) {
                if (pickedPhotoUri != null) {
                    AsyncImage(
                        model = pickedPhotoUri,
                        contentDescription = "Photo de profil",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                            .border(2.dp, YamiCyanPrimary, CircleShape),
                    )
                } else {
                    YamiAvatar(
                        title = "${firstName.trim()} ${lastName.trim()}".trim().ifBlank { "Yami" },
                        photoUrl = existingProfile?.photoUrl,
                        photoBase64 = existingProfile?.photoBase64,
                        size = 96.dp,
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(YamiCyanPrimary, YamiVioletAi)))
                        .border(2.dp, YamiBackground, CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Choisir une photo",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = firstName,
                    onValueChange = { firstName = it.take(40) },
                    label = { Text("Prénom") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_firstname_input"),
                )
                OutlinedTextField(
                    value = lastName,
                    onValueChange = { lastName = it.take(40) },
                    label = { Text("Nom") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("onboarding_lastname_input"),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = handle,
                onValueChange = { handle = it.take(40) },
                label = { Text("Identifiant (@pseudo)") },
                leadingIcon = {
                    Icon(Icons.Rounded.AlternateEmail, contentDescription = null, tint = YamiCyanPrimary)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_handle_input"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = verifiedEmail.ifBlank { "Compte Google" },
                onValueChange = {},
                enabled = false,
                label = { Text("Adresse e-mail vérifiée") },
                leadingIcon = {
                    Icon(Icons.Rounded.Email, contentDescription = null, tint = YamiEmeraldPrimary)
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_email_display"),
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it.take(160) },
                label = { Text("Bio (optionnel)") },
                maxLines = 2,
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_bio_input"),
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    color = YamiErrorRed.copy(alpha = 0.16f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall.copy(color = Color(0xFFFCA5A5)),
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            val canContinue = firstName.trim().length >= 2 &&
                lastName.trim().length >= 2 &&
                handle.trim().removePrefix("@").length >= 2 &&
                !isBusy

            Button(
                onClick = { onSubmit(firstName, lastName, handle, bio, pickedPhotoUri) },
                enabled = canContinue,
                colors = ButtonDefaults.buttonColors(containerColor = YamiCyanPrimary),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("onboarding_confirm_button"),
            ) {
                if (isBusy) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
                } else {
                    Text(
                        text = "Créer mon compte",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
        }
    }

    if (showPhotoCropDialog) {
        PhotoPickerAndCropDialog(
            initialImageBase64 = existingProfile?.photoBase64,
            isCircularCrop = true,
            title = "Photo de profil",
            onDismiss = { showPhotoCropDialog = false },
            onConfirmCroppedUri = { cropped ->
                pickedPhotoUri = cropped
                showPhotoCropDialog = false
            },
        )
    }
}
