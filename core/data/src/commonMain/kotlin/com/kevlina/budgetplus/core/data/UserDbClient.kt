package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.data.remote.User

/**
 *  Writes are no-ops when `allow_update_user` is false, e.g. in the insider app.
 */
interface UserDbClient {

    /**
     *  Get the latest user from the server.
     *  @return the user if found, null if the document does not exist.
     */
    suspend fun getUser(userId: String): User?

    /**
     *  Replaces the whole user document. Only call it with a user merged with the remote one,
     *  or it overwrites the fields it doesn't know about, like createdOn.
     */
    suspend fun setUser(user: User)

    /**
     *  Writes only the given fields of [user], and creates the document if it doesn't exist.
     *  [fields] are the [User] property names, e.g. "premium".
     */
    suspend fun updateUserFields(user: User, vararg fields: String)
}
