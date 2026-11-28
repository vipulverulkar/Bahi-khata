package com.bahikhata.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.feature.reminders.RemindersScreen
import com.bahikhata.app.feature.reminders.RemindersViewModel
import com.bahikhata.app.feature.reports.ReportsScreen
import com.bahikhata.app.feature.reports.ReportsViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Reports UI: totals, chart legend and transaction list. */
@RunWith(AndroidJUnit4::class)
class ReportsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businessId = harness.newBusiness()
        val accountId = harness.newAccount(businessId, "Report Rita")
        harness.record(businessId, accountId, TransactionType.RECEIVED, 2_000_00, "Fees")
        harness.record(businessId, accountId, TransactionType.PAID, 500_00, "Refund")
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    @Test
    fun totalsChartAndRowsRender() {
        val vm = ReportsViewModel(
            harness.transactions, harness.accounts, harness.businesses, harness.settings
        ).also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme { ReportsScreen(viewModel = vm) }
        }
        composeRule.waitForIdle()
        // Outer column first (the fixed-height inner list may be off-screen),
        // then the inner list itself to compose the row.
        composeRule.onNodeWithTag("reports_screen")
            .performScrollToNode(hasText("Transactions:", substring = true))
        composeRule.onNodeWithTag("reports_list")
            .performScrollToNode(hasText("Fees"))
        composeRule.onNodeWithText("Reports").assertIsDisplayed()
        // Totals repeat in the transaction rows. Paid amounts render negative.
        composeRule.onAllNodesWithText("₹2,000.00").assertCountEquals(2)
        composeRule.onAllNodesWithText("-₹500.00").assertCountEquals(2)
        composeRule.onNodeWithText("₹1,500.00").assertIsDisplayed()
        // Each label appears in the totals and again in the chart legend.
        composeRule.onAllNodesWithText("Money Received").assertCountEquals(2)
        composeRule.onAllNodesWithText("Money Paid").assertCountEquals(2)
        composeRule.onAllNodesWithText("Fees").assertCountEquals(1)
        composeRule.onNodeWithText("Transactions: 2").assertIsDisplayed()
    }
}

/** Reminders UI: outstanding accounts with WhatsApp action. */
@RunWith(AndroidJUnit4::class)
class RemindersUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businessId = harness.newBusiness("Reminder Store")
        val accountId = harness.newAccount(businessId, "Reminder Ram")
        harness.record(businessId, accountId, TransactionType.RECEIVED, 1_000_00)
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    @Test
    fun outstandingAccountWithShareAction() {
        val vm = RemindersViewModel(
            harness.accounts, harness.businesses,
            com.bahikhata.app.data.repository.ReminderRepositoryImpl(harness.db),
            harness.settings
        ).also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme { RemindersScreen(viewModel = vm) }
        }
        composeRule.waitForIdle()
        // 5,000 - 1,000 = 4,000 outstanding.
        composeRule.onNodeWithText("Reminder Ram").assertIsDisplayed()
        composeRule.onNodeWithText("4,000", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Share via WhatsApp").assertIsDisplayed()
    }
}
