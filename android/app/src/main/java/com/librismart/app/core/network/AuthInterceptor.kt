package com.librismart.app.core.network

import com.librismart.app.core.datastore.UserPreferencesManager
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.Response

class AuthInterceptor(
    private val preferencesManager: UserPreferencesManager
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val requestBuilder = chain.request().newBuilder()

        // Synchronously read stored token for the HTTP request header
        val token = runBlocking {
            preferencesManager.accessTokenFlow.firstOrNull()
        }

        if (!token.isNullOrBlank()) {
            requestBuilder.addHeader("Authorization", "Bearer $token")
        }

        requestBuilder.addHeader("Accept", "application/json")
        requestBuilder.addHeader("Content-Type", "application/json")

        val response = chain.proceed(requestBuilder.build())

        // Check if token has expired or session is invalid (HTTP 401 Unauthorized)
        if (response.code == 401) {
            val urlPath = chain.request().url.encodedPath
            val isAuthEndpoint = urlPath.contains("/auth/login") || urlPath.contains("/auth/register")
            if (!isAuthEndpoint && !token.isNullOrBlank()) {
                // Clear expired tokens so local state reflects unauthenticated status
                runBlocking {
                    preferencesManager.clearSession()
                }
                SessionManager.triggerSessionExpired("Your session has expired. Please sign in again.")
            }
        }

        return response
    }
}
