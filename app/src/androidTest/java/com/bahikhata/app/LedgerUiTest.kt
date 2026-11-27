package com.bahikhata.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.usecase.GetLedgerUseCase
import com.bahikhata.app.domain.usecase.ReverseTransactionUseCase
import com.bahikhata.app.feature.ledger.LedgerScreen
import com.bahikhata.app.feature.ledger.LedgerViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Ledger UI: running balances, edit/reverse actions, search filter. */
@RunWith(AndroidJUnit4::class)
class LedgerUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private var accountId: Long = 0L
    private var businessId: Long = 0L
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        businessId = harness.newBusiness()
        accountId = harness.newAccount(businessId, "Ledger Lalit")
        harness.record(
            businessId, accountId, TransactionType.RECEIVED, 2_000_00, "June payment"
        )
        harness.record(
            businessId, accountId, TransactionType.PAID, 500_00, "Advance refund"
        )
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    private fun show() {
        val session = com.bahikhata.app.core.security.StaffSession()
        session.signIn(com.bahikhata.app.domain.model.ActiveUser.Owner)
        showWith(session)
    }

    private fun showWith(session: com.bahikhata.app.core.security.StaffSession) {
        val vm = LedgerViewModel(
            GetLedgerUseCase(harness.transactions),
            ReverseTransactionUseCase(harness.transactions),
            harness.accounts,
            harness.businesses,
            harness.settings,
            session,
            SavedStateHandle(mapOf("accountId" to accountId)),
            harness.transactions
        ).also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme {
                LedgerScreen(
                    accountId = accountId,
                    viewModel = vm,
                    onAddTransaction = { _, _ -> },
                    onEditTransaction = {},
                    onArchived = {},
                    onSharePdf = {},
                    onShareCsv = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun rowsShowDescriptionsAndRunningBalances() {
        show()
        // 5,000 - 2,000 + 500 = 3,500 closing (header + last running balance).
        composeRule.onNodeWithText("Ledger Lalit").assertIsDisplayed()
        composeRule.onNodeWithText("June payment").assertIsDisplayed()
        composeRule.onNodeWithText("Advance refund").assertIsDisplayed()
        composeRule.onAllNodesWithText("3,500", substring = true).assertCountEquals(2)
        // Both rows are active, so each carries Edit + Reverse.
        composeRule.onAllNodesWithText("Edit", substring = true).assertCountEquals(2)
        composeRule.onAllNodesWithText("Reverse", substring = true).assertCountEquals(2)
    }

    @Test
    fun searchNarrowsLedgerRows() {
        show()
        composeRule.onNodeWithText("Search").performTextInput("June")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("June payment").assertIsDisplayed()
        composeRule.onNodeWithText("Advance refund").assertDoesNotExist()
    }

    @Test
    fun cashierSeesNoEditReverseOrArchive() {
        val session = com.bahikhata.app.core.security.StaffSession()
        session.signIn(
            com.bahikhata.app.domain.model.ActiveUser.Staff(
                id = 7L,
                name = "Cashier",
                role = com.bahikhata.app.domain.model.StaffRole.CASHIER,
                businessId = businessId
            )
        )
        showWith(session)
        // History stays visible; privileged actions do not.
        composeRule.onNodeWithText("June payment").assertIsDisplayed()
        composeRule.onNodeWithText("Edit", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Reverse", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Archive", substring = true).assertDoesNotExist()
    }
}
