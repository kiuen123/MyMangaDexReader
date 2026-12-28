package com.example.mymangadexreader.data.secret

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/**
 * In-memory session controller for Secret Mode.
 * Unlocked state lives ONLY in RAM and automatically reverts to false on app termination or lock().
 */
object SecretModeManager {
    private val _isUnlockedFlow = MutableStateFlow(false)
    val isUnlockedFlow: StateFlow<Boolean> = _isUnlockedFlow.asStateFlow()

    val isUnlocked: Boolean
        get() = _isUnlockedFlow.value

    @Volatile
    private var suppressAutoLockOnce: Boolean = false

    private val lockCleanupHooks = mutableListOf<(Context?) -> Unit>()

    fun registerCleanupHook(hook: (Context?) -> Unit) {
        synchronized(lockCleanupHooks) {
            if (!lockCleanupHooks.contains(hook)) {
                lockCleanupHooks.add(hook)
            }
        }
    }

    fun suppressNextAutoLock() {
        suppressAutoLockOnce = true
    }

    fun consumeSuppressAutoLock(): Boolean {
        val current = suppressAutoLockOnce
        suppressAutoLockOnce = false
        return current
    }

    internal fun markUnlocked() {
        _isUnlockedFlow.value = true
    }

    fun setupAndUnlock(password: String, biometricEnabled: Boolean) {
        SecretAuthManager.setPassword(password)
        SecretAuthManager.biometricEnabled = biometricEnabled
        _isUnlockedFlow.value = true
    }

    fun unlockWithPassword(password: String): PasswordVerifyResult {
        val result = SecretAuthManager.verifyPassword(password)
        if (result is PasswordVerifyResult.Success) {
            _isUnlockedFlow.value = true
        }
        return result
    }

    fun unlockWithBiometricSucceeded() {
        if (SecretAuthManager.isPasswordConfigured()) {
            _isUnlockedFlow.value = true
        }
    }

    fun lock(context: Context? = null) {
        _isUnlockedFlow.value = false
        suppressAutoLockOnce = false

        // Clean temporary shared image files so nothing leaks after leaving Secret Mode
        if (context != null) {
            runCatching {
                val shareDir = File(context.cacheDir, "shared_pages")
                if (shareDir.exists()) {
                    shareDir.deleteRecursively()
                }
            }
        }

        val hooks = synchronized(lockCleanupHooks) { lockCleanupHooks.toList() }
        hooks.forEach { hook -> runCatching { hook(context) } }
    }
}
