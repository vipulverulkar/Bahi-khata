package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.domain.usecase.EditTransactionUseCase
import com.bahikhata.app.domain.usecase.RecordTransactionUseCase
import com.bahikhata.app.feature.transactions.AddTransactionViewModel
import com.bahikhata.app.feature.transactions.AddTransactionScreen
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Money received flow: validation error, then a saved transaction. */
@RunWith(AndroidJUnit4::class)
class AddTransactionUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private var accountId: Long = 0L
    private var done = false
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businessId = harness.newBusiness()
        accountId = harness.newAccount(businessId, "Dinesh")
        done = false
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    private fun viewModel() = AddTransactionViewModel(
        RecordTransactionUseCase(harness.transactions),
        EditTransactionUseCase(harness.transactions),
        harness.accounts,
        harness.transactions,
        harness.businesses,
        harness.settings,
        harness.context,
        SavedStateHandle(
            mapOf("mode" to "RECEIVED", "accountId" to accountId, "editId" to -1L)
        )
    ).also { vmStore.put("vm${vmIndex++}", it) }

    private fun show() {
        composeRule.setContent {
            BahiKhataTheme {
                AddTransactionScreen(
                    mode = "RECEIVED",
                    editId = -1L,
                    viewModel = viewModel(),
                    onDone = { done = true }
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun scrollToSave() {
        composeRule.onNodeWithTag("tx_form")
            .performScrollToNode(hasText("Save"))
    }

    @Test
    fun emptyAmountShowsValidationError() {
        show()
        composeRule.onNodeWithText("Money Received").assertIsDisplayed()
        composeRule.onNodeWithText("Dinesh").assertIsDisplayed()
        scrollToSave()
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("greater than zero", substring = true)
            .assertIsDisplayed()
        assert(!done)
    }

    @Test
    fun savingValidTransactionCallsDone() {
        show()
        composeRule.onNodeWithText("Amount").performTextInput("2000")
        // Dismiss the keyboard so it cannot cover the Save button.
        composeRule.onNodeWithText("Amount").performImeAction()
        scrollToSave()
        composeRule.onNodeWithText("Save").performClick()
        // onDone fires on the Main thread; poll instead of assuming visibility.
        composeRule.waitUntil(10_000) { done }
        val summary = runBlocking { harness.accounts.accountSummary(accountId) }
        val closing = (summary as com.bahikhata.app.core.common.Result.Success)
            .data.closingBalance.paise
        assert(closing == 3_000_00L) { "expected 300000, was $closing" }
    }
}
