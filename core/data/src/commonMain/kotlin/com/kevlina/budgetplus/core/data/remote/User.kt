package com.kevlina.budgetplus.core.data.remote

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Immutable
@Serializable
data class User(
    val id: String = "",
    val name: String? = null,
    val photoUrl: String? = null,
    val premium: Boolean? = null,
    val createdOn: Long? = null,
    val lastActiveOn: Long? = null,
    val fcmToken: String? = null,
    val language: String? = null,
)

@Serializable
data class Author(
    val id: String = "",
    val name: String? = null,
)

/**
 * Every translation of R.string.anonymous_user. The name is saved in the language the user had at
 * that time, so it can't be compared with the current language only.
 */
private val anonymousNames = setOf("Anonymous", "匿名ユーザー", "익명 사용자", "匿名用戶", "匿名用户")

fun isAnonymousName(name: String?): Boolean = name.isNullOrBlank() || name in anonymousNames

val User.isAnonymous: Boolean get() = isAnonymousName(name)

fun User.toAuthor() = Author(id = id, name = name)