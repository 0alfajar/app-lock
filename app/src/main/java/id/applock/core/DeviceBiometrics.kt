package id.applock.core

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG
import android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_WEAK

internal class DeviceBiometrics(private val context: Context) {
    private val manager = context.getSystemService(BiometricManager::class.java)
    val supportsFace = context.packageManager.hasSystemFeature(PackageManager.FEATURE_FACE)
    private val fingerprintOnly = context.packageManager.hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) &&
        !supportsFace && !context.packageManager.hasSystemFeature(PackageManager.FEATURE_IRIS)

    val methodName: String
        get() = if (fingerprintOnly) "sidik jari" else "biometrik"

    fun authenticators(allowFace: Boolean) = if (supportsFace && allowFace) BIOMETRIC_WEAK else BIOMETRIC_STRONG

    fun status(allowFace: Boolean): Int = manager.canAuthenticate(authenticators(allowFace))

    fun canAuthenticate(allowFace: Boolean) = status(allowFace) == BiometricManager.BIOMETRIC_SUCCESS
}
