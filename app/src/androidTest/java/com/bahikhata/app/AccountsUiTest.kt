package com.bahikhata.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.feature.accounts.AccountsScreen
import com.bahikhata.app.feature.accounts.AccountsViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Accounts UI: live balances, direction labels, search and type filter. */
@RunWith(AndroidJUnit4::class)
class AccountsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private var openedLedger: Long? = null
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businessId = harness.newBusiness()
        val ramesh = harness.newAccount(businessId, "Ramesh")
        harness.newAccount(businessId, "SupplierAnand")
        harness.record(businessId, ramesh, TransactionType.RECEIVED, 2_000_00)
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    private fun viewModel() = AccountsViewModel(
        harness.accounts, harness.businesses, harness.settings,
        com.bahikhata.app.core.security.StaffSession()
    ).also { vmStore.put("vm${vmIndex++}", it) }

    private fun show() {
        composeRule.setContent {
            BahiKhataTheme {
                AccountsScreen(
                    viewModel = viewModel(),
                    onOpenLedger = { openedLedger = it },
                    onAddAccount = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun rowsShowLiveBalanceAndDirection() {
        show()
        // 5,000 opening - 2,000 received = 3,000 receivable.
        composeRule.onNodeWithText("Ramesh").assertIsDisplayed()
        composeRule.onNodeWithText("3,000", substring = true).assertIsDisplayed()
        // Both seeded accounts are receivables.
        composeRule.onAllNodesWithText("You Will Receive").assertCountEquals(2)
        composeRule.onNodeWithText("SupplierAnand").assertIsDisplayed()
    }

    @Test
    fun searchNarrowsList() {
        show()
        composeRule.onNodeWithText("Search").performTextInput("Ram")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ramesh").assertIsDisplayed()
        composeRule.onNodeWithText("SupplierAnand").assertDoesNotExist()
    }

    @Test
    fun openingLedgerNavigates() {
        show()
        composeRule.onNodeWithText("Ramesh").performClick()
        composeRule.waitForIdle()
        assert(openedLedger != null)
    }
}
