package com.kevlina.budgetplus.core.data

import androidx.datastore.preferences.core.stringPreferencesKey
import com.kevlina.budgetplus.core.common.UiTestFlags
import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.data.fixtures.FakeAppLanguageProvider
import com.kevlina.budgetplus.core.data.fixtures.FakeAuthState
import com.kevlina.budgetplus.core.data.fixtures.FakeCloudFunctionsCaller
import com.kevlina.budgetplus.core.data.fixtures.FakeCrashlyticsProvider
import com.kevlina.budgetplus.core.data.fixtures.FakeFcmTokenRequester
import com.kevlina.budgetplus.core.data.fixtures.FakeLogoutNavigation
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import com.kevlina.budgetplus.core.data.fixtures.FakeUserDbClient
import com.kevlina.budgetplus.core.data.remote.User
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthManagerImplTest {

    @Test
    fun `userState emits null when no user stored`() = runTest {
        val manager = createAuthManager()
        assertNull(manager.userState.value)
    }

    @Test
    fun `userId returns null when no user stored`() = runTest {
        val manager = createAuthManager()
        assertNull(manager.userId)
    }

    @Test
    fun `isPremium is false when no user stored`() = runTest {
        val manager = createAuthManager()
        assertFalse(manager.isPremium.value)
    }

    @Test
    fun `requireUserId throws when user is null`() = runTest {
        val manager = createAuthManager()
        assertFailsWith<IllegalArgumentException> {
            manager.requireUserId()
        }
    }

    @Test
    fun `requireUserId returns userId when user exists`() = runTest {
        val preference = FakePreference()
        val manager = createAuthManager(preference = preference)
        preference.setUser(User(id = "user123", name = "Alice"))
        assertEquals("user123", manager.userState.first { it != null }?.id)
        assertEquals("user123", manager.requireUserId())
    }

    // -- markPremium tests --

    @Test
    fun `markPremium does nothing when already same premium state`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(preference = preference, userDbClient = userDbClient)
        preference.setUser(User(id = "user1", premium = true))
        manager.userState.first { it != null }

        manager.markPremium(isPremium = true)

        // Should not have updated the DB
        assertFalse(userDbClient.users.containsKey("user1"))
    }

    @Test
    fun `markPremium updates user to premium in DB and preference`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val snackbarSender = FakeSnackbarSender()

        val manager = createAuthManager(
            preference = preference,
            userDbClient = userDbClient,
            snackbarSender = snackbarSender,
        )
        preference.setUser(User(id = "user1", name = "Alice", premium = false))
        manager.userState.first { it != null }

        manager.markPremium(isPremium = true)

        // User should be stored in DB with premium = true
        assertEquals(true, userDbClient.users["user1"]?.premium)
        // User in preference should be premium
        assertEquals(true, manager.userState.value?.premium)
        // Snackbar should have been sent
        assertNotNull(snackbarSender.lastSentMessageRes)
    }

    @Test
    fun `markPremium to false does not send snackbar`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val snackbarSender = FakeSnackbarSender()

        val manager = createAuthManager(
            preference = preference,
            userDbClient = userDbClient,
            snackbarSender = snackbarSender,
        )
        preference.setUser(User(id = "user1", name = "Alice", premium = true))
        manager.userState.first { it != null }

        manager.markPremium(isPremium = false)

        assertEquals(false, userDbClient.users["user1"]?.premium)
        assertNull(snackbarSender.lastSentMessageRes)
    }

    @Test
    fun `markPremium sends error on DB failure`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val testError = RuntimeException("DB error")
        userDbClient.setUserError = testError
        val snackbarSender = FakeSnackbarSender()

        val manager = createAuthManager(
            preference = preference,
            userDbClient = userDbClient,
            snackbarSender = snackbarSender,
        )
        preference.setUser(User(id = "user1", name = "Alice", premium = false))
        manager.userState.first { it != null }

        manager.markPremium(isPremium = true)

        assertEquals(testError, snackbarSender.lastSentError)
        // The local premium state must still flip even when the remote write fails, so the UI
        // (e.g. hiding the banner ad) reacts immediately regardless of network/DB latency.
        assertEquals(true, manager.userState.value?.premium)
    }

    @Test
    fun `markPremium does nothing when current user is null`() = runTest {
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(userDbClient = userDbClient)

        manager.markPremium(isPremium = true)

        assertTrue(userDbClient.users.isEmpty())
    }

    // -- updateFcmToken tests --

    @Test
    fun `updateFcmToken does nothing under UI tests`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(
            preference = preference,
            userDbClient = userDbClient,
        )
        preference.setUser(User(id = "user1", name = "Alice"))
        manager.userState.first { it != null }

        withUiTestFlags {
            manager.updateFcmToken("new_token")
        }

        assertTrue(userDbClient.users.isEmpty())
    }

    @Test
    fun `updateFcmToken does nothing when token is same as current`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(preference = preference, userDbClient = userDbClient)
        preference.setUser(User(id = "user1", name = "Alice", fcmToken = "same_token"))
        manager.userState.first { it != null }

        manager.updateFcmToken("same_token")

        assertTrue(userDbClient.users.isEmpty())
    }

    @Test
    fun `updateFcmToken does nothing when current user is null`() = runTest {
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(userDbClient = userDbClient)

        manager.updateFcmToken("new_token")

        assertTrue(userDbClient.users.isEmpty())
    }

    @Test
    fun `updateFcmToken updates token in DB and preference`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(preference = preference, userDbClient = userDbClient)
        preference.setUser(User(id = "user1", name = "Alice", fcmToken = "old_token"))
        manager.userState.first { it != null }

        manager.updateFcmToken("new_token")
        // Wait for the launched coroutine to complete
        testScheduler.advanceUntilIdle()

        assertEquals("new_token", userDbClient.users["user1"]?.fcmToken)
        assertEquals("new_token", manager.userState.value?.fcmToken)
    }

    // -- race condition regression tests --

    /**
     * Regression for the premium-being-clobbered race: markPremium and updateFcmToken each did a
     * non-atomic read-modify-write on the user preference. Because the DataStore-backed flow is
     * eventually consistent, updateFcmToken could read a stale snapshot (premium = null) taken
     * before markPremium's write propagated, then write it back and reset premium to null.
     */
    @Test
    fun `markPremium and updateFcmToken concurrently do not clobber each other`() = runTest {
        val preference = FakePreference()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(preference = preference, userDbClient = userDbClient)
        preference.setUser(User(id = "user1", name = "Alice", premium = false, fcmToken = "old_token"))
        manager.userState.first { it != null }

        // Launch both mutations; they interleave on the same test dispatcher.
        val premiumJob = launch { manager.markPremium(isPremium = true) }
        manager.updateFcmToken("new_token")
        premiumJob.join()
        testScheduler.advanceUntilIdle()

        // Both fields must survive, both locally and in the DB.
        val storedUser = manager.userState.value
        assertNotNull(storedUser)
        assertEquals(true, storedUser.premium)
        assertEquals("new_token", storedUser.fcmToken)
        assertEquals(true, userDbClient.users["user1"]?.premium)
        assertEquals("new_token", userDbClient.users["user1"]?.fcmToken)
    }

    /**
     * Regression for the original crash scenario: an auth-state-driven updateUser is in flight
     * (parked while fetching the remote user) when markPremium runs. The final merged write from
     * updateUser must not reset premium back to its pre-markPremium value.
     */
    @Test
    fun `markPremium during in-flight updateUser is not overridden`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        // Remote user has no premium (stale), which is what used to clobber the local premium.
        userDbClient.users["user1"] = User(id = "user1", name = "Alice", premium = false, createdOn = 1000L)
        val gate = CompletableDeferred<Unit>()
        userDbClient.getUserGate = gate

        val manager = createAuthManager(
            preference = preference,
            authState = authState,
            userDbClient = userDbClient,
        )
        preference.setUser(User(id = "user1", name = "Alice", premium = false))
        manager.userState.first { it != null }

        // Kick off updateUser via an auth state change; it parks inside getUser (gated).
        authState.authStateFlow.emit(User(id = "user1", name = "Alice"))
        testScheduler.advanceUntilIdle()

        // While updateUser is parked, flip to premium.
        manager.markPremium(isPremium = true)
        assertEquals(true, manager.userState.value?.premium)

        // Let updateUser finish its remote merge and final write.
        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        // Premium must still be true; the stale remote/updateUser write must not have reset it.
        assertEquals(true, manager.userState.value?.premium)
        assertEquals(true, userDbClient.users["user1"]?.premium)
    }

    // -- logout tests --
    @Test
    fun `logout signs out and tracks event`() = runTest {
        val authState = FakeAuthState()
        val tracker = FakeTracker()
        val manager = createAuthManager(authState = authState, tracker = tracker)

        manager.logout()

        assertEquals("logout", tracker.lastEventName)
        assertTrue(authState.signedOut)
    }

    // -- deleteUserAccount tests --

    @Test
    fun `deleteUserAccount calls cloud function and logs out`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val cloudFunctionsCaller = FakeCloudFunctionsCaller()
        val tracker = FakeTracker()
        val manager = createAuthManager(
            preference = preference,
            authState = authState,
            cloudFunctionsCaller = cloudFunctionsCaller,
            tracker = tracker,
        )
        preference.setUser(User(id = "user1", name = "Alice"))
        manager.userState.first { it != null }

        manager.deleteUserAccount()
        testScheduler.advanceUntilIdle()

        // deleteUserAccount calls logout() at the end, which sets lastEvent to "logout"
        assertEquals("logout", tracker.lastEventName)
        assertNotNull(cloudFunctionsCaller.lastCall)
        assertEquals("deleteUserAccount", cloudFunctionsCaller.lastCall?.first)
        assertEquals("asia-southeast1", cloudFunctionsCaller.lastCall?.second)
        assertTrue(authState.signedOut)
    }

    @Test
    fun `deleteUserAccount sends error on failure`() = runTest {
        val preference = FakePreference()
        val cloudFunctionsCaller = FakeCloudFunctionsCaller()
        val testError = RuntimeException("Function error")
        cloudFunctionsCaller.callError = testError
        val snackbarSender = FakeSnackbarSender()

        val manager = createAuthManager(
            preference = preference,
            cloudFunctionsCaller = cloudFunctionsCaller,
            snackbarSender = snackbarSender,
        )
        preference.setUser(User(id = "user1", name = "Alice"))
        manager.userState.first { it != null }

        manager.deleteUserAccount()
        testScheduler.advanceUntilIdle()

        assertEquals(testError, snackbarSender.lastSentError)
    }

    // -- renameUser tests --

    @Test
    fun `renameUser updates profile and tracks event`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val tracker = FakeTracker()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(
            preference = preference,
            authState = authState,
            tracker = tracker,
            userDbClient = userDbClient,
        )
        preference.setUser(User(id = "user1", name = "Alice"))
        manager.userState.first { it != null }

        manager.renameUser("Bob")

        assertEquals("Bob", authState.lastUpdatedDisplayName)
        assertEquals("user_renamed", tracker.lastEventName)
    }

    /**
     * Regression for the rename being reverted: the auth-state-driven updateUser on app start is
     * parked fetching the remote user (still the old name) when the user renames. Once it resumes,
     * its merge must not write the stale remote name over the new one.
     */
    @Test
    fun `renameUser during in-flight updateUser is not overridden`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["user1"] = User(id = "user1", name = "Alice", createdOn = 1000L)
        val gate = CompletableDeferred<Unit>()
        userDbClient.getUserGate = gate

        val manager = createAuthManager(
            preference = preference,
            authState = authState,
            userDbClient = userDbClient,
        )
        preference.setUser(User(id = "user1", name = "Alice"))
        manager.userState.first { it != null }

        // Kick off updateUser via an auth state change; it parks inside getUser (gated) with a
        // snapshot of the remote user that still has the old name.
        authState.authStateFlow.emit(User(id = "user1", name = "Alice"))
        testScheduler.advanceUntilIdle()

        // The rename's own remote fetch is not gated.
        userDbClient.getUserGate = null
        val renameJob = launch { manager.renameUser("Bob") }
        testScheduler.advanceUntilIdle()

        // Let the auth-state updateUser finish its remote merge and final write.
        gate.complete(Unit)
        renameJob.join()
        testScheduler.advanceUntilIdle()

        assertEquals("Bob", manager.userState.value?.name)
        assertEquals("Bob", userDbClient.users["user1"]?.name)
    }

    // -- auth state changed tests --

    @Test
    fun `auth state change with null user triggers logout navigation`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val logoutNavigation = FakeLogoutNavigation()
        val manager = createAuthManager(
            preference = preference,
            authState = authState,
            logoutNavigation = logoutNavigation,
        )
        // Set up a user first
        preference.setUser(User(id = "user1", name = "Alice"))
        manager.userState.first { it != null }

        // Emit null auth state (user signed out)
        authState.authStateFlow.emit(null)
        testScheduler.advanceUntilIdle()

        assertTrue(logoutNavigation.navigated)
        assertNull(manager.userState.value)
    }

    @Test
    fun `auth state change with user updates crashlytics and preference`() = runTest {
        val authState = FakeAuthState()
        val crashlyticsProvider = FakeCrashlyticsProvider()
        val userDbClient = FakeUserDbClient()
        val manager = createAuthManager(
            authState = authState,
            crashlyticsProvider = crashlyticsProvider,
            userDbClient = userDbClient,
        )

        // Emit auth state with a new user
        authState.authStateFlow.emit(
            User(id = "user1", name = "Alice", photoUrl = "photo.jpg")
        )
        testScheduler.advanceUntilIdle()

        assertEquals("user1", crashlyticsProvider.lastUserId)
        // User should be stored in preference
        assertNotNull(manager.userState.value)
        assertEquals("user1", manager.userState.value?.id)
    }

    @Test
    fun `auth state change merges with existing remote user`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        // Pre-populate remote user with premium and custom name
        userDbClient.users["user1"] = User(
            id = "user1",
            name = "RemoteName",
            premium = true,
            createdOn = 1000L,
            fcmToken = "remote_token"
        )
        val fcmTokenRequester = FakeFcmTokenRequester(token = null)
        val manager = createAuthManager(
            authState = authState,
            userDbClient = userDbClient,
            fcmTokenRequester = fcmTokenRequester,
        )

        // Emit auth state
        authState.authStateFlow.emit(
            User(id = "user1", name = "AuthName")
        )
        testScheduler.advanceUntilIdle()

        // Merged user should use remote's name, premium, internal, createdOn, fcmToken
        val storedUser = manager.userState.value
        assertNotNull(storedUser)
        assertEquals("RemoteName", storedUser.name)
        assertEquals(true, storedUser.premium)
        assertEquals(1000L, storedUser.createdOn)
        assertEquals("remote_token", storedUser.fcmToken)
    }

    @Test
    fun `auth state change uses fcm token from provider when available`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["user1"] = User(
            id = "user1",
            name = "Alice",
            fcmToken = "old_remote_token"
        )
        val fcmTokenRequester = FakeFcmTokenRequester(token = "new_local_token")
        createAuthManager(
            authState = authState,
            userDbClient = userDbClient,
            fcmTokenRequester = fcmTokenRequester,
        )

        authState.authStateFlow.emit(
            User(id = "user1", name = "Alice")
        )
        testScheduler.advanceUntilIdle()

        // FCM token from provider should take precedence over remote
        val storedUser = userDbClient.users["user1"]
        assertNotNull(storedUser)
        assertEquals("new_local_token", storedUser.fcmToken)
    }

    @Test
    fun `auth state change creates new user in DB when not found remotely`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        val fcmTokenRequester = FakeFcmTokenRequester(token = "my_token")
        createAuthManager(
            authState = authState,
            userDbClient = userDbClient,
            fcmTokenRequester = fcmTokenRequester,
        )

        authState.authStateFlow.emit(
            User(id = "new_user", name = "NewUser")
        )
        testScheduler.advanceUntilIdle()

        // User should be created in DB
        val dbUser = userDbClient.users["new_user"]
        assertNotNull(dbUser)
        assertEquals("NewUser", dbUser.name)
        assertEquals("my_token", dbUser.fcmToken)
    }

    @Test
    fun `auth state change skips fcm token under UI tests`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        val fcmTokenRequester = FakeFcmTokenRequester(token = "should_not_be_used")
        createAuthManager(
            authState = authState,
            userDbClient = userDbClient,
            fcmTokenRequester = fcmTokenRequester,
        )

        withUiTestFlags {
            authState.authStateFlow.emit(
                User(id = "user1", name = "Alice")
            )
            testScheduler.advanceUntilIdle()
        }

        val dbUser = userDbClient.users["user1"]
        assertNotNull(dbUser)
        assertNull(dbUser.fcmToken)
    }

    @Test
    fun `auth state change handles DB failure gracefully`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.getUserError = RuntimeException("DB unavailable")
        val manager = createAuthManager(
            authState = authState,
            userDbClient = userDbClient,
        )

        authState.authStateFlow.emit(
            User(id = "user1", name = "Alice")
        )
        testScheduler.advanceUntilIdle()

        // User should still be stored in preference (set before DB call)
        assertNotNull(manager.userState.value)
        assertEquals("user1", manager.userState.value?.id)
    }

    // -- account switching tests --

    @Test
    fun `switching to a new account after logout does not inherit createdOn`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["userA"] = User(id = "userA", name = "Alice", createdOn = 1000L)
        val manager = createAuthManager(authState = authState, userDbClient = userDbClient)

        authState.authStateFlow.emit(User(id = "userA", name = "Alice"))
        testScheduler.advanceUntilIdle()
        assertEquals(1000L, manager.userState.value?.createdOn)

        authState.authStateFlow.emit(null)
        testScheduler.advanceUntilIdle()
        authState.authStateFlow.emit(User(id = "userB", name = "Bob"))
        testScheduler.advanceUntilIdle()

        assertEquals("userB", manager.userState.value?.id)
        assertTrue(manager.userState.value?.createdOn != 1000L)
        assertTrue(userDbClient.users["userB"]?.createdOn != 1000L)
    }

    @Test
    fun `switching to a new account without a sign out in between does not inherit createdOn`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["userA"] = User(id = "userA", name = "Alice", premium = true, createdOn = 1000L)
        val manager = createAuthManager(authState = authState, userDbClient = userDbClient)

        authState.authStateFlow.emit(User(id = "userA", name = "Alice"))
        testScheduler.advanceUntilIdle()
        assertEquals(1000L, manager.userState.value?.createdOn)

        authState.authStateFlow.emit(User(id = "userB", name = "Bob"))
        testScheduler.advanceUntilIdle()

        assertEquals("userB", manager.userState.value?.id)
        assertTrue(manager.userState.value?.createdOn != 1000L)
        assertTrue(userDbClient.users["userB"]?.createdOn != 1000L)
        assertTrue(userDbClient.users["userB"]?.premium != true)
    }

    /**
     * Regression for createdOn being overridden on account switch: after a logout the stored user
     * is cleared, so updateUser stores a placeholder with createdOn = now before fetching the
     * remote user. RevenueCat reacts to the new user id and calls markPremium meanwhile, which
     * used to write the whole placeholder to the DB and replace the remote createdOn.
     */
    @Test
    fun `markPremium while signing in to an existing account keeps the remote createdOn`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["userB"] = User(id = "userB", name = "Bob", createdOn = 1000L)
        val gate = CompletableDeferred<Unit>()
        val manager = createAuthManager(authState = authState, userDbClient = userDbClient)

        // Fetching the remote user is slow, so updateUser parks after storing the placeholder.
        userDbClient.getUserGate = gate
        authState.authStateFlow.emit(User(id = "userB", name = "Bob"))
        testScheduler.advanceUntilIdle()
        assertEquals("userB", manager.userState.value?.id)

        manager.markPremium(isPremium = true)
        // The remote user gets the premium change only.
        assertEquals(1000L, userDbClient.users["userB"]?.createdOn)
        assertEquals("Bob", userDbClient.users["userB"]?.name)

        gate.complete(Unit)
        testScheduler.advanceUntilIdle()

        assertEquals(1000L, manager.userState.value?.createdOn)
        assertEquals(true, manager.userState.value?.premium)
        assertEquals(1000L, userDbClient.users["userB"]?.createdOn)
        assertEquals(true, userDbClient.users["userB"]?.premium)
    }

    /**
     * Regression for new users ending up without createdOn: on Android, requesting the fcm token
     * triggers FcmService.onRegistered, which calls updateFcmToken before updateUser fetches the
     * remote user. It writes only the token, so it creates a document without createdOn and name,
     * and updateUser used to take those missing fields from it.
     */
    @Test
    fun `updateFcmToken while signing up keeps createdOn and name of the new user`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        val tokenGate = CompletableDeferred<String?>()
        val manager = createAuthManager(
            authState = authState,
            userDbClient = userDbClient,
            fcmTokenRequester = object : FcmTokenRequester {
                override suspend fun getToken(): String? = tokenGate.await()
            },
        )

        // updateUser parks on the token request, before fetching the remote user.
        authState.authStateFlow.emit(User(id = "new_user", name = "Alice", createdOn = 1000L))
        testScheduler.advanceUntilIdle()

        // FcmService.onRegistered creates the document with the token only.
        manager.updateFcmToken("new_token")
        testScheduler.advanceUntilIdle()
        assertEquals(User(id = "new_user", fcmToken = "new_token"), userDbClient.users["new_user"])

        // The request itself always returns null on Android.
        tokenGate.complete(null)
        testScheduler.advanceUntilIdle()

        val dbUser = assertNotNull(userDbClient.users["new_user"])
        assertEquals(1000L, dbUser.createdOn)
        assertEquals("Alice", dbUser.name)
        assertEquals("new_token", dbUser.fcmToken)
        assertEquals(dbUser, manager.userState.value)
    }

    @Test
    fun `remote user without createdOn is repaired with the account creation time`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        val brokenUser = User(id = "user1", name = "Alice", createdOn = null)
        userDbClient.users["user1"] = brokenUser
        preference.setUser(brokenUser)
        val manager = createAuthManager(
            preference = preference,
            authState = authState,
            userDbClient = userDbClient,
        )

        authState.authStateFlow.emit(User(id = "user1", name = "Alice", createdOn = 1000L))
        testScheduler.advanceUntilIdle()

        assertEquals(1000L, userDbClient.users["user1"]?.createdOn)
        assertEquals(1000L, manager.userState.value?.createdOn)
    }

    @Test
    fun `account creation time takes precedence over the remote createdOn`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        // The remote createdOn was overwritten with a later time.
        userDbClient.users["user1"] = User(id = "user1", name = "Alice", createdOn = 2000L)
        val manager = createAuthManager(authState = authState, userDbClient = userDbClient)

        authState.authStateFlow.emit(User(id = "user1", name = "Alice", createdOn = 1000L))
        testScheduler.advanceUntilIdle()

        assertEquals(1000L, userDbClient.users["user1"]?.createdOn)
        assertEquals(1000L, manager.userState.value?.createdOn)
    }

    // -- anonymous name tests --

    @Test
    fun `name from auth replaces the anonymous remote name in any language`() = runTest {
        listOf("Anonymous", "匿名ユーザー", "익명 사용자", "匿名用戶", "匿名用户", "").forEach { anonymousName ->
            val authState = FakeAuthState()
            val userDbClient = FakeUserDbClient()
            userDbClient.users["user1"] = User(id = "user1", name = anonymousName)
            val manager = createAuthManager(authState = authState, userDbClient = userDbClient)

            authState.authStateFlow.emit(User(id = "user1", name = "Alice"))
            testScheduler.advanceUntilIdle()

            assertEquals("Alice", userDbClient.users["user1"]?.name)
            assertEquals("Alice", manager.userState.value?.name)
        }
    }

    @Test
    fun `stored name is kept while fetching the remote user when auth has no name`() = runTest {
        val preference = FakePreference()
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["user1"] = User(id = "user1", name = "Alice")
        preference.setUser(User(id = "user1", name = "Alice"))
        val gate = CompletableDeferred<Unit>()
        userDbClient.getUserGate = gate
        val manager = createAuthManager(preference = preference, authState = authState, userDbClient = userDbClient)

        authState.authStateFlow.emit(User(id = "user1", name = "Anonymous"))
        testScheduler.advanceUntilIdle()
        assertEquals("Alice", manager.userState.value?.name)

        gate.complete(Unit)
        testScheduler.advanceUntilIdle()
        assertEquals("Alice", userDbClient.users["user1"]?.name)
    }

    /**
     * Apple provides the name outside of the token, so the auth state change saves the new user as
     * anonymous. The sign in name could arrive while that update is still in progress.
     */
    @Test
    fun `saveSignInName replaces the anonymous name of a new user`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        val gate = CompletableDeferred<Unit>()
        userDbClient.getUserGate = gate
        val manager = createAuthManager(authState = authState, userDbClient = userDbClient)

        val saveJob = launch { manager.saveSignInName(userId = "user1", name = "王小明") }
        testScheduler.runCurrent()
        authState.authStateFlow.emit(User(id = "user1", name = "Anonymous", createdOn = 1000L))
        testScheduler.runCurrent()
        gate.complete(Unit)
        saveJob.join()

        assertEquals("王小明", authState.lastUpdatedDisplayName)
        assertEquals("王小明", userDbClient.users["user1"]?.name)
        assertEquals("王小明", manager.userState.value?.name)
        assertEquals(1000L, userDbClient.users["user1"]?.createdOn)
    }

    @Test
    fun `saveSignInName keeps the name that the user already has`() = runTest {
        val authState = FakeAuthState()
        val userDbClient = FakeUserDbClient()
        userDbClient.users["user1"] = User(id = "user1", name = "Nickname")
        val manager = createAuthManager(authState = authState, userDbClient = userDbClient)
        authState.authStateFlow.emit(User(id = "user1", name = "Anonymous"))
        testScheduler.advanceUntilIdle()

        manager.saveSignInName(userId = "user1", name = "Alice")

        assertEquals("Nickname", userDbClient.users["user1"]?.name)
        assertEquals("Nickname", manager.userState.value?.name)
    }

    // -- isPremium tests --

    @Test
    fun `isPremium reflects user premium state`() = runTest {
        val preference = FakePreference()
        val manager = createAuthManager(preference = preference)

        assertFalse(manager.isPremium.value)

        preference.setUser(User(id = "user1", premium = true))
        manager.userState.first { it?.premium == true }
        assertTrue(manager.isPremium.value)

        preference.setUser(User(id = "user1", premium = false))
        manager.userState.first { it?.premium != true }
        assertFalse(manager.isPremium.value)
    }

    // -- Test setup --

    private fun TestScope.createAuthManager(
        preference: FakePreference = FakePreference(),
        authState: FakeAuthState = FakeAuthState(),
        tracker: FakeTracker = FakeTracker(),
        userDbClient: FakeUserDbClient = FakeUserDbClient(),
        fcmTokenRequester: FcmTokenRequester = FakeFcmTokenRequester(),
        crashlyticsProvider: FakeCrashlyticsProvider = FakeCrashlyticsProvider(),
        cloudFunctionsCaller: FakeCloudFunctionsCaller = FakeCloudFunctionsCaller(),
        logoutNavigation: FakeLogoutNavigation = FakeLogoutNavigation(),
        snackbarSender: FakeSnackbarSender = FakeSnackbarSender(),
    ) = AuthManagerImpl(
        preference = preference,
        tracker = lazy { tracker },
        logoutNavigation = logoutNavigation,
        snackbarSender = snackbarSender,
        appScope = backgroundScope + UnconfinedTestDispatcher(testScheduler),
        authState = authState,
        userDbClient = userDbClient,
        fcmTokenRequester = fcmTokenRequester,
        crashlyticsProvider = crashlyticsProvider,
        cloudFunctionsCaller = cloudFunctionsCaller,
        appLanguageProvider = FakeAppLanguageProvider(),
    )
}

private inline fun withUiTestFlags(block: () -> Unit) {
    UiTestFlags.enabled = true
    try {
        block()
    } finally {
        UiTestFlags.enabled = false
    }
}

private suspend fun FakePreference.setUser(user: User) {
    update(
        key = stringPreferencesKey("currentUser"),
        serializer = User.serializer(),
        value = user,
    )
}
