package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.domain.usecase.GetDashboardSummaryUseCase
import com.bahikhata.app.feature.dashboard.DashboardScreen
import com.bahikhata.app.feature.dashboard.DashboardViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Dashboard UI: business name, live totals and recent activity. */
@RunWith(AndroidJUnit4::class)
class DashboardUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businessId = harness.newBusiness("Dashboard Store")
        val accountId = harness.newAccount(businessId, "Dash Customer")
        harness.record(businessId, accountId, TransactionType.RECEIVED, 2_000_00, "Shop sale")
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    @Test
    fun totalsAndRecentAreLive() {
        val vm = DashboardViewModel(
            GetDashboardSummaryUseCase(harness.accounts, harness.transactions),
            harness.businesses,
            harness.transactions,
            harness.settings,
            com.bahikhata.app.core.security.StaffSession()
        ).also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme {
                DashboardScreen(
                    viewModel = vm,
                    onAddTransaction = {},
                    onOpenLedger = {},
                    onOpenBusinesses = {},
                    onOpenReports = {},
                    onOpenReminders = {},
                    onOpenInvoices = {},
                    onOpenInventory = {}
                )
            }
        }
        // Room Flows emit off the main thread; wait for the business row.
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Dashboard Store")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Dashboard Store").assertIsDisplayed()
        // 5,000 - 2,000 = 3,000 receivable.
        composeRule.onNodeWithText("3,000", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Shop sale").assertIsDisplayed()
        composeRule.onNodeWithText("Money Received").assertIsDisplayed()
        composeRule.onNodeWithText("Money Paid").assertIsDisplayed()
    }
}
