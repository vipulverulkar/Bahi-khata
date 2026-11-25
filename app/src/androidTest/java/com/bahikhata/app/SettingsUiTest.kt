package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import kotlinx.coroutines.flow.first
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.core.security.BiometricHelper
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.feature.settings.SettingsScreen
import com.bahikhata.app.feature.settings.SettingsViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Settings UI: sections render, language toggle flips and restores. */
@RunWith(AndroidJUnit4::class)
class SettingsUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private lateinit var prefs: PreferencesManager
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup(): Unit = runBlocking {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        harness.newBusiness()
        prefs = PreferencesManager(harness.context)
        prefs.setLanguage("en")
    }

    @After
    fun teardown(): Unit = runBlocking {
        vmStore.clear()
        prefs.setLanguage("en")
        prefs.setAutoBackup(false)
        WorkManager.getInstance(harness.context).cancelUniqueWork("daily_backup")
        harness.close()
    }

    private fun show() {
        val session = com.bahikhata.app.core.security.StaffSession()
        session.signIn(com.bahikhata.app.domain.model.ActiveUser.Owner)
        val vm = SettingsViewModel(
            harness.settings,
            harness.businesses,
            PinManager(harness.context),
            BiometricHelper(harness.context),
            WorkManager.getInstance(harness.context),
            session
        ).also { vmStore.put("vm${vmIndex++}", it) }
        composeRule.setContent {
            BahiKhataTheme {
                SettingsScreen(
                    viewModel = vm,
                    onOpenBackup = {},
                    onOpenUpi = {},
                    onOpenBusinesses = {},
                    onChangePin = {},
                    onOpenAbout = {},
                    onLockNow = {}
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun scrollTo(label: String) {
        composeRule.onNodeWithTag("settings_list")
            .performScrollToNode(hasText(label))
    }

    @Test
    fun sectionsRender() {
        show()
        composeRule.onNodeWithText("Settings").assertIsDisplayed()
        scrollTo("Business preferences")
        composeRule.onNodeWithText("Business preferences").assertIsDisplayed()
        scrollTo("Theme")
        composeRule.onNodeWithText("Theme").assertIsDisplayed()
        scrollTo("Security")
        composeRule.onNodeWithText("Security").assertIsDisplayed()
        scrollTo("Daily auto-backup")
        composeRule.onNodeWithText("Daily auto-backup").assertIsDisplayed()
        scrollTo("About")
        composeRule.onNodeWithText("About").assertIsDisplayed()
    }

    @Test
    fun languageToggleFlipsAndRestores() {
        show()
        // English -> Hindi.
        composeRule.onNodeWithTag("language_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("हिन्दी").assertIsDisplayed()

        // Hindi -> English.
        composeRule.onNodeWithTag("language_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("English").assertIsDisplayed()
    }

    @Test
    fun autoBackupSwitchToggles() {
        show()
        scrollTo("Daily auto-backup")
        composeRule.onNodeWithTag("auto_backup_switch").performClick()
        // DataStore writes on a background dispatcher; poll for completion.
        composeRule.waitUntil(10_000) {
            runBlocking { prefs.observeAutoBackup().first() }
        }
    }
}
