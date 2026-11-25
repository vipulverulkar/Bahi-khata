package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.feature.inventory.InventoryScreen
import com.bahikhata.app.feature.inventory.InventoryViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Inventory UI: list with quantities, low-stock badge and search. */
@RunWith(AndroidJUnit4::class)
class InventoryUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private val vmStore = ViewModelStore()
    private var vmIndex = 0
    private var openedItem: Long? = null

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businessId = harness.newBusiness()
        harness.stock.saveItem(
            com.bahikhata.app.domain.model.StockItem(
                uuid = java.util.UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Rice Bag",
                unit = "pcs",
                quantityMilli = 10_000L,
                reorderLevelMilli = 2_000L
            )
        )
        harness.stock.saveItem(
            com.bahikhata.app.domain.model.StockItem(
                uuid = java.util.UUID.randomUUID().toString(),
                businessId = businessId,
                name = "Dal Lentils",
                unit = "kg",
                quantityMilli = 1_000L,
                reorderLevelMilli = 2_000L
            )
        )
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    private fun show() {
        val vm = InventoryViewModel(harness.stock, harness.settings)
            .also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme {
                InventoryScreen(
                    viewModel = vm,
                    onOpenItem = { openedItem = it },
                    onNewItem = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun rowsShowQuantitiesAndLowStockBadge() {
        show()
        composeRule.onNodeWithText("Rice Bag").assertIsDisplayed()
        composeRule.onNodeWithText("10 pcs").assertIsDisplayed()
        composeRule.onNodeWithText("Dal Lentils").assertIsDisplayed()
        composeRule.onNodeWithText("Low stock").assertIsDisplayed()
    }

    @Test
    fun searchNarrowsList() {
        show()
        composeRule.onNodeWithText("Search").performTextInput("Rice")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rice Bag").assertIsDisplayed()
        composeRule.onNodeWithText("Dal Lentils").assertDoesNotExist()
    }

    @Test
    fun openingItemNavigates() {
        show()
        composeRule.onNodeWithText("Rice Bag").performClick()
        composeRule.waitForIdle()
        assert(openedItem != null)
    }
}
