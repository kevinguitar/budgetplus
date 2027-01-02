package com.kevlina.budgetplus.core.data

import androidx.datastore.preferences.core.stringPreferencesKey
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.anonymous_user
import budgetplus.core.common.generated.resources.premium_unlocked
import com.kevlina.budgetplus.core.common.AppCoroutineScope
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.common.UiTestFlags
import com.kevlina.budgetplus.core.common.mapState
import com.kevlina.budgetplus.core.data.local.Preference
import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.data.remote.isAnonymousName
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.compose.resources.getString
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
internal class AuthManagerImpl(
    private val preference: Preference,
    private val tracker: Lazy<Tracker>,
    private val logoutNavigation: LogoutNavigation,
    private val snackbarSender: SnackbarSender,
    @AppCoroutineScope private val appScope: CoroutineScope,
    private val authState: AuthState,
    private val userDbClient: UserDbClient,
    private val fcmTokenRequester: FcmTokenRequester,
    private val crashlyticsProvider: CrashlyticsProvider,
    private val cloudFunctionsCaller: CloudFunctionsCaller,
    private val appLanguageProvider: AppLanguageProvider,
) : AuthManager {

    private val currentUserKey = stringPreferencesKey("currentUser")
    private val currentUserFlow = preference.of(currentUserKey, User.serializer())
    private val updateUserMutex = Mutex()

    // UI tests still write the user (e.g. rename), but never register a push token.
    private val allowUpdateFcmToken get() = !UiTestFlags.enabled

    override val userState: StateFlow<User?> = currentUserFlow.stateIn(
        scope = appScope,
        started = SharingStarted.Eagerly,
        // Critical default value for app start
        initialValue = runBlocking { currentUserFlow.first() }
    )
    private val currentUser: User? get() = userState.value

    override val isPremium: StateFlow<Boolean> = userState.mapState { it?.premium == true }
    override val userId: String? get() = userState.value?.id

    init {
        authState
            .authStateChanged
            .onEach(::updateUser)
            .launchIn(appScope)
    }

    override fun requireUserId(): String {
        return requireNotNull(userId) { "User is null." }
    }

    override suspend fun renameUser(newName: String) {
        val user = currentUser ?: error("Current user is null.")
        authState.updateCurrentUserProfile(displayName = newName)
        updateUser(
            user = user.copy(name = newName),
            newName = newName
        )
        tracker.value.logEvent("user_renamed")
    }

    override suspend fun saveSignInName(userId: String, name: String) {
        authState.updateCurrentUserProfile(displayName = name)
        // The user is stored by the auth state change, which could come after the sign in completes.
        val user = withTimeoutOrNull(5.seconds) {
            userState.first { it?.id == userId }
        }
        if (user == null) {
            Logger.w("The signed in user isn't stored in time, its name will be saved on the next launch.")
            return
        }
        updateUser(user.copy(name = name))
    }

    override suspend fun markPremium(isPremium: Boolean) {
        if (currentUser?.premium == isPremium) return

        val premiumUser = updateUserPreference { it?.copy(premium = isPremium) } ?: return
        if (isPremium) {
            tracker.value.logEvent("buy_premium_success")
            snackbarSender.send(Res.string.premium_unlocked)
        }

        try {
            userDbClient.updateUserFields(premiumUser, "premium")
        } catch (e: Exception) {
            snackbarSender.sendError(e)
        }
    }

    override fun updateFcmToken(newToken: String) {
        Logger.d("New fcm token: $newToken")
        if (!allowUpdateFcmToken) return
        if (currentUser?.fcmToken == newToken) {
            Logger.d("Fcm token is the same, skip the update.")
            return
        }

        appScope.launch {
            try {
                val userWithNewToken = updateUserPreference { it?.copy(fcmToken = newToken) } ?: return@launch
                userDbClient.updateUserFields(userWithNewToken, "fcmToken")
            } catch (e: Exception) {
                Logger.w(e, "Failed to update fcm token")
            }
        }
    }

    override suspend fun logout() {
        tracker.value.logEvent("logout")
        authState.signOut()
    }

    override fun deleteUserAccount(): Job = appScope.launch {
        tracker.value.logEvent("delete_account")
        val userId = userId ?: return@launch
        try {
            cloudFunctionsCaller.call(
                functionName = "deleteUserAccount",
                region = "asia-southeast1",
                data = mapOf("userId" to userId)
            )

            logout()
        } catch (e: Exception) {
            snackbarSender.sendError(e)
        }
    }

    /**
     * Runs one update at a time. Each update merges with a remote user fetched mid-way, so an
     * overlapping one (e.g. the auth state update on app start, parked on a slow network) would
     * finish with a stale remote name and revert a rename that completed in the meantime.
     */
    private suspend fun updateUser(user: User?, newName: String? = null) {
        updateUserMutex.withLock { doUpdateUser(user, newName) }
    }

    private suspend fun doUpdateUser(user: User?, newName: String?) {
        if (user == null) {
            clearUser()
            return
        }

        // Associate the crash report with Budget+ user
        crashlyticsProvider.setUserId(user.id)

        val userWithExclusiveFields = updateUserPreference { storedUser ->
            // Don't carry the fields of another account over, e.g. after switching accounts.
            val currentUser = storedUser?.takeIf { it.id == user.id }
            user.copy(
                // Auth may not know the name, don't show the user as anonymous until the remote user is fetched.
                name = user.name.takeUnless(::isAnonymousName) ?: currentUser?.name ?: user.name,
                premium = currentUser?.premium,
                createdOn = user.createdOn ?: currentUser?.createdOn,
                lastActiveOn = Clock.System.now().toEpochMilliseconds(),
                fcmToken = currentUser?.fcmToken,
                language = appLanguageProvider.getLanguage()
            )
        } ?: return

        val fcmToken = if (allowUpdateFcmToken) {
            fcmTokenRequester.getToken()
        } else {
            null
        }

        try {
            // Get the latest remote user from the server
            val remoteUser = userDbClient.getUser(user.id)
            if (remoteUser != null) {
                val mergedUser = updateUserPreference { storedUser ->
                    val currentUser = storedUser?.takeIf { it.id == user.id }
                    userWithExclusiveFields.copy(
                        name = newName
                            // The name from Auth is better than an anonymous one.
                            ?: remoteUser.name.takeUnless(::isAnonymousName)
                            ?: userWithExclusiveFields.name
                            ?: getString(Res.string.anonymous_user),
                        // In case that premium state get overridden by the stale server state.
                        premium = currentUser?.premium ?: remoteUser.premium,
                        createdOn = user.createdOn ?: remoteUser.createdOn,
                        fcmToken = fcmToken ?: currentUser?.fcmToken ?: remoteUser.fcmToken
                    )
                }!!
                userDbClient.setUser(mergedUser)
            } else {
                Logger.i("Can't find user in the db yet, set it with the data what we have in place.")
                userDbClient.setUser(userWithExclusiveFields.copy(fcmToken = fcmToken))
            }
        } catch (e: Exception) {
            Logger.w(e, "AuthManager update failed")
        }
    }

    /**
     * Atomically transforms the persisted user. [transform] receives the freshest persisted value
     * and returns the new value to store, or `null` to leave it unchanged. Returns the value that
     * is now persisted (either the transformed value or the unchanged current value).
     */
    private suspend fun updateUserPreference(transform: suspend (current: User?) -> User?): User? {
        return preference.updateTransform(currentUserKey, User.serializer()) { current ->
            transform(current)
        }
    }

    private suspend fun clearUser() {
        preference.remove(currentUserKey)
        logoutNavigation.navigate()
    }
}