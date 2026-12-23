package com.switz.admin.data

import android.content.Context
import com.switz.admin.BuildConfig

/** Manual dependency container. */
class AppContainer(val appContext: Context) {
    val auth: AdminAuthRepository by lazy { AdminAuthRepository(appContext) }
    val firestore: AdminFirestoreRepository by lazy { AdminFirestoreRepository(appContext) }
    val api: AdminApiClient by lazy {
        AdminApiClient(
            baseUrl = BuildConfig.ADMIN_API_BASE_URL,
            tokenProvider = { auth.getFreshIdToken() }
        )
    }
}
