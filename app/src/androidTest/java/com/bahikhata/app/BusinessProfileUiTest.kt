package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.feature.business.BusinessEditorScreen
import com.bahikhata.app.feature.business.BusinessEditorViewModel
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Business profile editing: rename, GSTIN validation, persistence. */
@RunWith(AndroidJUnit4::class)
class BusinessProfileUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private var businessId: Long = 0L
    private val vmStore = ViewModelStore()
    private var vmIndex = 0
    private var done = false

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        val businesses: BusinessRepository = BusinessRepositoryImpl(harness.db)
        businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Old Shop Name",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    private fun show() {
        val vm = BusinessEditorViewModel(
            BusinessRepositoryImpl(harness.db),
            harness.context,
            SavedStateHandle(mapOf("businessId" to businessId))
        ).also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme {
                BusinessEditorScreen(viewModel = vm, onDone = { done = true })
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun renameAndGstinPersist() {
        show()
        composeRule.onNodeWithText("Old Shop Name").assertIsDisplayed()
        composeRule.onNodeWithText("Old Shop Name").performTextInput(" Renamed")
        composeRule.onNodeWithText("GSTIN", substring = true).performTextInput("27AAPCS1234F1Z5")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitUntil(10_000) { done }

        val updated = runBlocking {
            BusinessRepositoryImpl(harness.db).getBusiness(businessId)!!
        }
        assert(updated.name.contains("Renamed"))
        assert(updated.gstin == "27AAPCS1234F1Z5")
    }

    @Test
    fun invalidGstinBlocked() {
        show()
        // The exact label text identifies the GSTIN field unambiguously.
        composeRule.onNodeWithText("GSTIN (optional)").performTextInput("BOGUS")
        composeRule.onNodeWithText("Save").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("valid GSTIN", substring = true).assertIsDisplayed()
        assert(!done)
    }
}
