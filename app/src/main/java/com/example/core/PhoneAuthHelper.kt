package com.example.core

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

sealed interface PhoneVerificationUiState {
    data object Idle : PhoneVerificationUiState
    data object SendingSms : PhoneVerificationUiState
    data class CodeSent(val verificationId: String, val phoneE164: String) : PhoneVerificationUiState
    data object VerifyingCode : PhoneVerificationUiState
    data class Verified(val phoneE164: String) : PhoneVerificationUiState
}

object PhoneAuthHelper {

    fun normalizePhoneE164(rawInput: String): String? {
        val trimmed = rawInput.trim()
            .replace(" ", "")
            .replace("-", "")
            .replace(".", "")
            .replace("(", "")
            .replace(")", "")
        if (trimmed.isEmpty()) return null
        val normalized = if (trimmed.startsWith("00")) "+${trimmed.drop(2)}" else trimmed
        return if (Regex("^\\+[1-9]\\d{7,14}$").matches(normalized)) normalized else null
    }

    fun phoneRegistryKey(phoneE164: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(phoneE164.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(40)
    }

    fun sendVerificationSms(
        context: Context,
        auth: FirebaseAuth,
        phoneE164: String,
        forceResendingToken: PhoneAuthProvider.ForceResendingToken? = null,
        onAutoVerified: (PhoneAuthCredential, String) -> Unit,
        onCodeSent: (verificationId: String, token: PhoneAuthProvider.ForceResendingToken) -> Unit,
        onError: (String) -> Unit,
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            onError("Impossible de lancer la vérification SMS depuis cet écran.")
            return
        }

        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                onAutoVerified(credential, phoneE164)
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onError(mapPhoneAuthError(e))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken,
            ) {
                onCodeSent(verificationId, token)
            }
        }

        val builder = PhoneAuthOptions.newBuilder(auth)
            .setPhoneNumber(phoneE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)
        if (forceResendingToken != null) {
            builder.setForceResendingToken(forceResendingToken)
        }
        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    suspend fun linkOrUpdatePhoneCredential(
        auth: FirebaseAuth,
        credential: PhoneAuthCredential,
    ): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Session Google introuvable."))
        return try {
            user.linkWithCredential(credential).await()
            Result.success(Unit)
        } catch (e: FirebaseAuthException) {
            when (e.errorCode) {
                "ERROR_PROVIDER_ALREADY_LINKED" -> {
                    try {
                        user.updatePhoneNumber(credential).await()
                        Result.success(Unit)
                    } catch (updateErr: Exception) {
                        Result.failure(IllegalStateException(mapPhoneAuthError(updateErr)))
                    }
                }
                else -> Result.failure(IllegalStateException(mapPhoneAuthError(e)))
            }
        } catch (e: Exception) {
            Result.failure(IllegalStateException(mapPhoneAuthError(e)))
        }
    }

    fun mapPhoneAuthError(e: Exception): String {
        if (e is FirebaseTooManyRequestsException) {
            return "Trop de demandes SMS. Réessayez dans quelques minutes."
        }
        if (e is FirebaseAuthException) {
            return when (e.errorCode) {
                "ERROR_INVALID_PHONE_NUMBER" -> "Numéro invalide. Utilisez l'indicatif pays (ex: +224... ou +33...)."
                "ERROR_MISSING_PHONE_NUMBER" -> "Veuillez saisir un numéro de téléphone."
                "ERROR_INVALID_VERIFICATION_CODE" -> "Code SMS incorrect."
                "ERROR_SESSION_EXPIRED" -> "Le code SMS a expiré. Demandez un nouvel envoi."
                "ERROR_CREDENTIAL_ALREADY_IN_USE" -> "Ce numéro est déjà associé à un autre compte Yami."
                "ERROR_OPERATION_NOT_ALLOWED" -> "L'authentification par SMS n'est pas activée dans Firebase Console."
                "ERROR_QUOTA_EXCEEDED" -> "Quota SMS temporairement atteint. Réessayez plus tard."
                else -> e.localizedMessage ?: "Échec de vérification SMS."
            }
        }
        return e.localizedMessage ?: "Impossible de vérifier ce numéro."
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
