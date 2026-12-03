package com.bahikhata.app

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.core.security.StaffSession
import com.bahikhata.app.data.repository.AuditRepositoryImpl
import com.bahikhata.app.data.repository.InvoiceRepositoryImpl
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.model.TransactionType
import com.bahikhata.app.feature.audit.AuditLogScreen
import com.bahikhata.app.feature.audit.AuditLogViewModel
import com.bahikhata.app.feature.reports.AdvancedReportsViewModel
import com.bahikhata.app.feature.reports.ReportsScreen
import com.bahikhata.app.feature.reports.ReportsViewModel
import com.bahikhata.app.feature.transactions.EntriesScreen
import com.bahikhata.app.feature.transactions.EntriesViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Renders the new Entries search, report tabs and activity log. */
@RunWith(AndroidJUnit4::class)
class NewScreensUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private val vmStore = ViewModelStore()
    private var businessId = 0L

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        businessId = harness.newBusiness("Screens Shop")
        val asha = harness.newAccount(businessId, "Asha Stores")
        val bharat = harness.newAccount(businessId, "Bharat Dairy")
        harness.record(businessId, asha, TransactionType.RECEIVED, 300_00, "Milk money")
        harness.record(businessId, bharat, TransactionType.PAID, 120_00, "Ghee")
        harness.stock.saveItem(
            StockItem(uuid = "", businessId = businessId, name = "Paneer", quantityMilli = 4_000, saleRateMinor = 250_00)
        )
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    @Test
    fun entriesSearchNarrowsTheList() {
        val vm = EntriesViewModel(harness.transactions, harness.businesses, harness.settings)
            .also { vmStore.put("entries", it) }
        composeRule.setContent { BahiKhataTheme { EntriesScreen(viewModel = vm, onAddTransaction = {}) } }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Bharat Dairy")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Asha Stores").assertIsDisplayed()
        composeRule.onNodeWithTag("entries_search").performTextInput("milk")
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Bharat Dairy")).fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithText("Asha Stores").assertIsDisplayed()
        composeRule.onNodeWithText("Clear filters").assertIsDisplayed()
    }

    @Test
    fun reportTabsShowStockValueAndCashBook() {
        val summary = ReportsViewModel(harness.transactions, harness.accounts, harness.businesses, harness.settings)
            .also { vmStore.put("summary", it) }
        val advanced = AdvancedReportsViewModel(
            harness.transactions, harness.accounts, InvoiceRepositoryImpl(harness.db),
            harness.stock, harness.businesses, harness.settings
        ).also { vmStore.put("advanced", it) }
        composeRule.setContent {
            BahiKhataTheme { ReportsScreen(viewModel = summary, advanced = advanced) }
        }
        composeRule.onNodeWithTag("report_kind_STOCK").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Total stock value")).fetchSemanticsNodes().isNotEmpty()
        }
        // 4 × ₹250 = ₹1,000.
        composeRule.onNodeWithText("Paneer").performScrollTo().assertIsDisplayed()
        // Shown as the total and as Paneer's row value.
        composeRule.onAllNodes(hasText("₹1,000.00")).assertCountEquals(2)

        composeRule.onNodeWithTag("report_kind_CASH_BOOK").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Closing cash")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Export PDF").assertIsDisplayed()
    }

    @Test
    fun activityLogListsRecordedEntries() {
        val session = StaffSession().apply { signIn(ActiveUser.Owner) }
        val vm = AuditLogViewModel(AuditRepositoryImpl(harness.db, session), harness.businesses, harness.settings, session)
            .also { vmStore.put("audit", it) }
        composeRule.setContent { BahiKhataTheme { AuditLogScreen(viewModel = vm) } }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText("Money received recorded")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Payment recorded").assertIsDisplayed()
    }
}
