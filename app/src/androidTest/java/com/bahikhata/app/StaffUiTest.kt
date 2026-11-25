package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.core.security.StaffSession
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.assignableRoles
import com.bahikhata.app.domain.model.assignableRoles
import com.bahikhata.app.feature.staff.StaffScreen
import com.bahikhata.app.feature.staff.StaffViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Staff management UI: list, archive, and cashier gating. */
@RunWith(AndroidJUnit4::class)
class StaffUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private var businessId: Long = 0L
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        businessId = harness.newBusiness()
        harness.staff.createStaff(
            businessId, "Counter Raj", "+9199999", StaffRole.CASHIER, "2468",
            assignableRoles(ActiveUser.Owner)
        )
    }

    @After
    fun teardown() {
        vmStore.clear()
        harness.close()
    }

    private fun show(session: StaffSession = StaffSession().also {
        it.signIn(ActiveUser.Owner)
    }) {
        val vm = StaffViewModel(harness.staff, harness.settings, session)
            .also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme {
                StaffScreen(
                    viewModel = vm,
                    onOpenStaff = {},
                    onNewStaff = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun ownerSeesStaffAndCanArchive() {
        show()
        composeRule.onNodeWithText("Counter Raj").assertIsDisplayed()
        composeRule.onNodeWithText("CASHIER").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_fab").performClick()
        composeRule.waitForIdle()
        // FAB exists for the owner (no crash on click; onNewStaff is a no-op).
        composeRule.onNodeWithText("Delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Counter Raj").assertDoesNotExist()
    }

    @Test
    fun cashierSeesNoManagementActions() {
        val session = StaffSession()
        session.signIn(
            ActiveUser.Staff(
                id = 9L, name = "Counter Raj",
                role = StaffRole.CASHIER, businessId = businessId
            )
        )
        show(session)
        composeRule.onNodeWithText("Counter Raj").assertIsDisplayed()
        composeRule.onNodeWithTag("staff_fab").assertDoesNotExist()
        composeRule.onNodeWithText("Delete").assertDoesNotExist()
    }
}
