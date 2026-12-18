package com.haircutstream.app.data.auth

import android.accounts.Account
import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class GoogleAuthManager(private val context: Context) {

    companion object {
        const val DRIVE_READONLY_SCOPE = "https://www.googleapis.com/auth/drive.readonly"
        private const val OAUTH_SCOPE = "oauth2:$DRIVE_READONLY_SCOPE"
    }

    private fun buildSignInClient(): GoogleSignInClient {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(Scope(DRIVE_READONLY_SCOPE))
            .build()
        return GoogleSignIn.getClient(context, gso)
    }

    /**
     * Signs out the cached GoogleSignInClient first so the Android account picker
     * always prompts the user to select between their two Google accounts.
     */
    suspend fun getAccountPickerIntent(): Intent = withContext(Dispatchers.IO) {
        val client = buildSignInClient()
        runCatching { Tasks.await(client.signOut()) }
        client.signInIntent
    }

    suspend fun getAccessToken(accountEmail: String): Result<String> = withContext(Dispatchers.IO) {
        if (accountEmail.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("No Google account configured"))
        }
        try {
            val account = Account(accountEmail, "com.google")
            val token = GoogleAuthUtil.getToken(context, account, OAUTH_SCOPE)
            Result.success(token)
        } catch (e: UserRecoverableAuthException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun refreshAccessToken(accountEmail: String, expiredToken: String): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                GoogleAuthUtil.clearToken(context, expiredToken)
                val account = Account(accountEmail, "com.google")
                val freshToken = GoogleAuthUtil.getToken(context, account, OAUTH_SCOPE)
                Result.success(freshToken)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
