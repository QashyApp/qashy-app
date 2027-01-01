package com.qashyapp.qashy.lock

import android.app.Activity
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import javax.crypto.Cipher
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine

/** The phone's own fingerprint, face and screen-lock prompt. */
class Biometrics(activity: Activity, private val gate: Gate) {
    /** The activity showing the prompt. A turn of the phone replaces it; the prompt must follow. */
    @Volatile var activity: Activity = activity
        private set

    fun attach(activity: Activity) {
        this.activity = activity
    }

    private val manager get() = activity.getSystemService(BiometricManager::class.java)

    /** A fingerprint or face strong enough to guard a key is set up. */
    val hasBiometrics: Boolean
        get() = manager.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS

    /** The phone has a screen lock of any kind to ask for. */
    val hasScreenLock: Boolean
        get() = manager.canAuthenticate(BIOMETRIC_STRONG or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS

    /** Fingerprint, face or the screen lock's PIN. False if dismissed. */
    suspend fun confirm(title: String): Boolean =
        ask(title, BIOMETRIC_STRONG or DEVICE_CREDENTIAL) != null

    /** Fingerprint or face only, which lets the key behind [cipher] be used once. Null if dismissed. */
    suspend fun unlock(title: String, dismiss: String, cipher: Cipher): Cipher? =
        ask(title, BIOMETRIC_STRONG, dismiss, BiometricPrompt.CryptoObject(cipher))?.cryptoObject?.cipher

    /** One prompt at a time: null while another is up. */
    private suspend fun ask(
        title: String,
        allowed: Int,
        dismiss: String? = null,
        crypto: BiometricPrompt.CryptoObject? = null,
    ): BiometricPrompt.AuthenticationResult? = if (gate.prompting) null else suspendCancellableCoroutine { waiting ->
        val cancel = CancellationSignal()
        waiting.invokeOnCancellation {
            cancel.cancel()
            gate.promptClosed(passed = false)
        }

        fun done(result: BiometricPrompt.AuthenticationResult?) {
            // A late answer to a prompt that was given up on says nothing.
            if (!waiting.isActive) return
            gate.promptClosed(passed = result != null)
            waiting.resume(result)
        }

        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = done(result)

            override fun onAuthenticationError(code: Int, message: CharSequence) = done(null)
        }
        val builder = BiometricPrompt.Builder(activity).setTitle(title).setAllowedAuthenticators(allowed)
        // The phone allows a button of our own only when its PIN isn't offered. A tap on it reports
        // nothing else, so it has to end the wait itself.
        if (dismiss != null) builder.setNegativeButton(dismiss, activity.mainExecutor) { _, _ -> done(null) }

        gate.promptOpened()
        try {
            val prompt = builder.build()
            if (crypto == null) {
                prompt.authenticate(cancel, activity.mainExecutor, callback)
            } else {
                prompt.authenticate(crypto, cancel, activity.mainExecutor, callback)
            }
        } catch (error: Exception) {
            // A prompt that never came up must not hold off the lock.
            gate.promptClosed(passed = false)
            waiting.resumeWithException(error)
        }
    }
}
