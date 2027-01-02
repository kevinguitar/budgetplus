package com.kevlina.budgetplus.feature.auth

import androidx.lifecycle.ViewModel
import budgetplus.core.common.generated.resources.Res
import budgetplus.core.common.generated.resources.auth_success
import com.kevlina.budgetplus.core.common.Logger
import com.kevlina.budgetplus.core.common.MetaAppEvents
import com.kevlina.budgetplus.core.common.SnackbarSender
import com.kevlina.budgetplus.core.common.Tracker
import com.kevlina.budgetplus.core.data.AuthManager
import dev.gitlive.firebase.Firebase
import dev.gitlive.firebase.auth.AuthResult
import dev.gitlive.firebase.auth.FirebaseAuth
import dev.gitlive.firebase.auth.GoogleAuthProvider
import dev.gitlive.firebase.auth.OAuthProvider
import dev.gitlive.firebase.auth.auth
import dev.zacsweers.metro.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.jetbrains.compose.resources.getString

expect val isAppleSignInAvailable: Boolean

expect class AuthViewModel : ViewModel {
    val commonAuthViewModel: CommonAuthViewModel

    fun checkAuthorizedAccounts(enableAutoSignIn: Boolean)
    fun signInWithGoogle()
    fun signInWithApple()
    fun signInAnonymouslyForUiTest()
}

@Inject
class CommonAuthViewModel(
    private val snackbarSender: SnackbarSender,
    private val tracker: Tracker,
    private val metaAppEvents: MetaAppEvents,
    private val authSuccessNavigation: AuthSuccessNavigation,
    private val authManager: AuthManager,
) {
    val isLoading: StateFlow<Boolean>
        field = MutableStateFlow(false)

    private val auth: FirebaseAuth by lazy { Firebase.auth }

    suspend fun proceedGoogleSignInWithIdToken(idToken: String, accessToken: String?) {
        tracker.logEvent("sign_in_with_google")

        val credential = GoogleAuthProvider.credential(idToken, accessToken)
        try {
            val result = auth.signInWithCredential(credential)
            onLoginCompleted(result, method = "google")
        } catch (e: Exception) {
            snackbarSender.sendError(e)
        }
    }

    suspend fun signInAnonymouslyForUiTest() {
        isLoading.value = true
        try {
            onLoginCompleted(auth.signInAnonymously(), method = "anonymous")
        } catch (e: Exception) {
            snackbarSender.sendError(e)
        } finally {
            isLoading.value = false
        }
    }

    /**
     *  @param fullName Apple only provides it when the user authorizes the app for the first time, and
     *  it isn't in the [idToken], so Firebase Auth doesn't know it.
     */
    suspend fun proceedAppleSignIn(idToken: String, rawNonce: String, fullName: String?) {
        tracker.logEvent("sign_in_with_apple")

        val credential = OAuthProvider.credential(
            providerId = "apple.com",
            idToken = idToken,
            rawNonce = rawNonce
        )
        try {
            isLoading.value = true
            val result = auth.signInWithCredential(credential)
            val user = result.user
            if (user != null && user.displayName.isNullOrBlank() && !fullName.isNullOrBlank()) {
                saveSignInName(userId = user.uid, name = fullName)
            }
            onLoginCompleted(result, method = "apple")
        } catch (e: Exception) {
            snackbarSender.sendError(e)
        } finally {
            isLoading.value = false
        }
    }

    private suspend fun saveSignInName(userId: String, name: String) {
        try {
            authManager.saveSignInName(userId = userId, name = name)
        } catch (e: Exception) {
            // The user is signed in already, they can still rename themselves.
            Logger.e(e, "Failed to save the sign in name")
        }
    }

    private suspend fun onLoginCompleted(result: AuthResult, method: String) {
        val isNewUser = result.additionalUserInfo?.isNewUser == true
        tracker.logEvent(if (isNewUser) "sign_up" else "login")
        if (isNewUser) {
            metaAppEvents.logCompleteRegistration(method)
        }
        redirectUser(result.user?.displayName.orEmpty())
    }

    private suspend fun redirectUser(name: String) {
        isLoading.value = true

        if (name.isNotBlank()) {
            val message = getString(Res.string.auth_success, name)
            snackbarSender.send(message)
        }

        authSuccessNavigation.navigate()
        isLoading.value = false
    }
}
