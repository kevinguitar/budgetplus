package com.kevlina.budgetplus.core.data

import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.data.remote.UsersDb
import dev.gitlive.firebase.firestore.CollectionReference
import dev.gitlive.firebase.firestore.Source
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Named

@ContributesBinding(AppScope::class)
internal class UserDbClientImpl(
    @UsersDb private val usersDb: Lazy<CollectionReference>,
    @Named("allow_update_user") private val allowUpdateUser: Boolean,
) : UserDbClient {

    override suspend fun getUser(userId: String): User? {
        val snapshot = usersDb.value.document(userId).get(Source.SERVER)
        return if (snapshot.exists) {
            snapshot.data<User>()
        } else {
            null
        }
    }

    override suspend fun setUser(user: User) {
        if (!allowUpdateUser) return
        usersDb.value.document(user.id).set(user)
    }

    override suspend fun updateUserFields(user: User, vararg fields: String) {
        if (!allowUpdateUser) return
        usersDb.value.document(user.id).set(user, *fields)
    }
}
