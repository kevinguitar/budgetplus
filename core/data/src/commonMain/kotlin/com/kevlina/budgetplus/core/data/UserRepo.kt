package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.data.remote.User
import kotlinx.coroutines.flow.StateFlow

interface UserRepo {

    /**
     *  Members of the current book, including the current user. It updates once the other members are
     *  loaded.
     */
    val bookMembers: StateFlow<List<User>>

    fun getUser(userId: String): User?

}