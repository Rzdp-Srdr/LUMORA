package com.example.lumora.data

import android.accounts.AccountManager
import android.content.Context
import android.content.Intent

object GoogleAccountHelper {

    fun createChooseGoogleAccountIntent(context: Context): Intent {
        return AccountManager.newChooseAccountIntent(
            null,
            null,
            arrayOf("com.google"),
            null,
            null,
            null,
            null
        )
    }

    fun isValidGoogleEmail(email: String): Boolean {
        val trimmed = email.trim()
        return trimmed.contains("@") && trimmed.substringAfter("@").contains(".") && trimmed.length >= 6
    }

    fun isValidGeminiApiKeyFormat(key: String): Boolean {
        val trimmed = key.trim()
        return trimmed.length >= 20 && !trimmed.contains(" ")
    }
}
