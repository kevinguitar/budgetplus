package com.kevlina.budgetplus.book

import com.kevlina.budgetplus.core.common.fixtures.FakeSnackbarSender
import com.kevlina.budgetplus.core.common.fixtures.FakeTracker
import com.kevlina.budgetplus.core.common.nav.BookDest
import com.kevlina.budgetplus.core.common.nav.BottomNavTab
import com.kevlina.budgetplus.core.common.nav.NavController
import com.kevlina.budgetplus.core.data.fixtures.FakeAuthManager
import com.kevlina.budgetplus.core.data.fixtures.FakeBookRepo
import com.kevlina.budgetplus.core.data.fixtures.FakePreference
import com.kevlina.budgetplus.core.data.remote.Book
import com.kevlina.budgetplus.core.data.remote.User
import com.kevlina.budgetplus.core.unit.test.BaseTest
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NamePromptViewModelTest : BaseTest(useUnconfinedDispatcher = true, observeComposeSnapshots = true) {

    private val sharedBook = Book(id = "book", authors = listOf("user", "member"))
    private val preference = FakePreference()
    private val snackbarSender = FakeSnackbarSender()
    private val navController = NavController<BookDest>(startRoot = BottomNavTab.Add.root)

    @Test
    fun `asks an anonymous user in a shared book`() = runTest(testDispatcher) {
        assertTrue(createModel(name = "匿名用戶").isShown.value)
    }

    @Test
    fun `doesn't ask a user with a name`() = runTest(testDispatcher) {
        assertFalse(createModel(name = "Alice").isShown.value)
    }

    @Test
    fun `doesn't ask when nobody else is in the book`() = runTest(testDispatcher) {
        assertFalse(createModel(book = Book(id = "book", authors = listOf("user"))).isShown.value)
        assertFalse(createModel(book = null).isShown.value)
    }

    @Test
    fun `only asks on the record screen`() = runTest(testDispatcher) {
        val model = createModel()
        navController.navigate(BookDest.UnlockPremium)
        assertFalse(model.isShown.value)
    }

    @Test
    fun `doesn't ask again after it's dismissed`() = runTest(testDispatcher) {
        createModel().dismiss()
        assertFalse(createModel().isShown.value)
    }

    @Test
    fun `saves the name`() = runTest(testDispatcher) {
        val authManager = FakeAuthManager(user = User(id = "user", name = "Anonymous"))
        val model = createModel(authManager = authManager)

        // The dialog calls both.
        model.saveName("Alice")
        model.dismiss()

        assertEquals("Alice", authManager.userState.value?.name)
        assertEquals(listOf<Any>("Alice"), snackbarSender.lastSentFormatArgs)
        assertFalse(model.isShown.value)
    }

    @Test
    fun `asks again on the next launch when saving the name fails`() = runTest(testDispatcher) {
        val error = IllegalStateException("offline")
        val authManager = FakeAuthManager(user = User(id = "user", name = "Anonymous"))
        authManager.renameUserError = error
        val model = createModel(authManager = authManager)

        model.saveName("Alice")
        model.dismiss()

        assertEquals<Throwable?>(error, snackbarSender.lastSentError)
        assertFalse(model.isShown.value)
        assertTrue(createModel(authManager = authManager).isShown.value)
    }

    private fun TestScope.createModel(
        name: String = "Anonymous",
        book: Book? = sharedBook,
        authManager: FakeAuthManager = FakeAuthManager(user = User(id = "user", name = name)),
    ): NamePromptViewModel {
        val model = NamePromptViewModel(
            authManager = authManager,
            preference = preference,
            snackbarSender = snackbarSender,
            tracker = FakeTracker(),
            bookRepo = FakeBookRepo(book = book),
            navController = navController,
        )
        model.isShown.launchIn(backgroundScope)
        return model
    }
}
