package com.hpprint.app.ui.screen.certscan

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat

/** 设备是否设置了锁屏（PIN / 图案 / 密码 / 生物识别）。 */
fun isDeviceSecure(context: Context): Boolean =
    (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)?.isDeviceSecure == true

/** 身份验证句柄：调用系统生物识别 / 锁屏凭据，回调是否通过。 */
class CertAuthHandle internal constructor(
    private val authenticate: (title: String, subtitle: String, onResult: (Boolean) -> Unit) -> Unit,
) {
    fun request(title: String, subtitle: String, onResult: (Boolean) -> Unit) =
        authenticate(title, subtitle, onResult)
}

/**
 * 证件页的身份验证：优先系统 BiometricPrompt（生物识别 + 设备凭据），
 * 低版本或生物识别不可用时退回系统锁屏凭据确认页。
 */
@Composable
fun rememberCertAuth(): CertAuthHandle {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val executor = remember(context) { ContextCompat.getMainExecutor(context) }
    val pending = remember { mutableStateOf<((Boolean) -> Unit)?>(null) }
    val promptRef = remember { mutableStateOf<BiometricPrompt?>(null) }

    val credentialLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val callback = pending.value
        pending.value = null
        callback?.invoke(result.resultCode == Activity.RESULT_OK)
    }

    fun credentialFallback(title: String, subtitle: String, onResult: (Boolean) -> Unit) {
        val km = context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
        val intent = km?.createConfirmDeviceCredentialIntent(title, subtitle)
        if (intent == null) {
            onResult(false)
            return
        }
        pending.value = onResult
        runCatching { credentialLauncher.launch(intent) }.onFailure {
            pending.value = null
            onResult(false)
        }
    }

    return remember(activity, executor) {
        CertAuthHandle { title, subtitle, onResult ->
            val host = activity
            if (host == null) {
                onResult(false)
                return@CertAuthHandle
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching {
                    val builder = BiometricPrompt.Builder(host)
                        .setTitle(title)
                        .setSubtitle(subtitle)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        builder.setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        builder.setDeviceCredentialAllowed(true)
                    }
                    val prompt = builder.build()
                    promptRef.value = prompt
                    val callback = object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: BiometricPrompt.AuthenticationResult?
                        ) {
                            promptRef.value = null
                            onResult(true)
                        }

                        override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                            promptRef.value = null
                            val fallback = errorCode == BiometricPrompt.BIOMETRIC_ERROR_NO_BIOMETRICS ||
                                errorCode == BiometricPrompt.BIOMETRIC_ERROR_HW_UNAVAILABLE
                            if (fallback) credentialFallback(title, subtitle, onResult) else onResult(false)
                        }

                        override fun onAuthenticationFailed() {
                            // 单次识别失败（如手指没放好）不终止，继续等待系统重试。
                        }
                    }
                    prompt.authenticate(CancellationSignal(), executor, callback)
                }.onFailure {
                    credentialFallback(title, subtitle, onResult)
                }
            } else {
                credentialFallback(title, subtitle, onResult)
            }
        }
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}
