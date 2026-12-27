package com.kevlina.budgetplus.feature.add.record

import com.kevlina.budgetplus.core.data.AuthManager
import com.kevlina.budgetplus.core.data.UserRepo
import com.kevlina.budgetplus.core.data.remote.User
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine

/**
 * Holds the member who spent or earned the record, which is the current user unless another member
 * of the book is picked.
 */
@Inject
class RecordAuthorViewModel(
    userRepo: UserRepo,
    private val authManager: AuthManager,
) {
    private val pickedUserId = MutableStateFlow<String?>(null)

    val members: StateFlow<List<User>> = userRepo.bookMembers

    val authorFlow: Flow<User?> = combine(members, pickedUserId, authManager.userState) { _, _, _ -> author }

    /**
     * Falls back to the current user when the picked member isn't in the book, e.g. after switching
     * to another book.
     */
    val author: User?
        get() = members.value.find { it.id == pickedUserId.value } ?: authManager.userState.value

    fun setAuthor(user: User) {
        pickedUserId.value = user.id
    }

    fun reset() {
        pickedUserId.value = null
    }
}
