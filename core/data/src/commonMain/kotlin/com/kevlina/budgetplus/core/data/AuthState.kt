package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.data.remote.User
import kotlinx.coroutines.flow.Flow

interface AuthState {

    val authStateChanged: Flow<User?>

    suspend fun signOut()

    /**
     *  @return The signed in user with the new name.
     */
    suspend fun updateCurrentUserProfile(displayName: String): User
}