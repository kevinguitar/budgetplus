package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.data.remote.User
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow

interface AuthManager {

    val userState: StateFlow<User?>
    val isPremium: StateFlow<Boolean>

    val userId: String?
    fun requireUserId(): String

    suspend fun renameUser(newName: String)

    /**
     *  Saves the [name] provided by the sign in provider, when Firebase Auth doesn't get it by itself.
     *  It doesn't replace the name that the user already has.
     */
    suspend fun saveSignInName(userId: String, name: String)

    suspend fun markPremium(isPremium: Boolean)

    fun updateFcmToken(newToken: String)

    suspend fun logout()

    fun deleteUserAccount(): Job

}