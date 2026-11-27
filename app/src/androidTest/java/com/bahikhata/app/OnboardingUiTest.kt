package com.bahikhata.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.designsystem.BahiKhataTheme
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.feature.onboarding.OnboardingScreen
import com.bahikhata.app.feature.onboarding.OnboardingViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Onboarding UI: language options are always enabled (regression test for
 * the "English is disabled" bug) and the flow renders in both languages.
 */
@RunWith(AndroidJUnit4::class)
class OnboardingUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var harness: UiHarness
    private var navigated = false
    private val vmStore = ViewModelStore()
    private var vmIndex = 0

    @Before
    fun setup() {
        harness = UiHarness(ApplicationProvider.getApplicationContext())
        navigated = false
    }

    @After
    fun teardown() {
        // ViewModelStore.clear() stops infinite Flow collectors so later
        // tests see a quiet process.
        vmStore.clear()
        harness.close()
    }

    private fun viewModel() = OnboardingViewModel(
        PreferencesManager(harness.context),
        PinManager(harness.context),
        harness.db,
        com.bahikhata.app.core.security.StaffSession()
    ).also { vmStore.put("vm${vmIndex++}", it) }

    @Test
    fun bothLanguagesEnabledAndSelectable() {
        composeRule.setContent {
            BahiKhataTheme {
                OnboardingScreen(viewModel = viewModel(), onDone = { navigated = true })
            }
        }
        // Regression: English used to render disabled because it was the default.
        composeRule.onNodeWithText("English").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithText("हिन्दी").assertIsDisplayed().assertIsEnabled()

        composeRule.onNodeWithText("हिन्दी").performClick()
        composeRule.onNodeWithText("English").assertIsEnabled().performClick()
        composeRule.onNodeWithText("English").assertIsEnabled()
    }

    @Test
    fun getStartedPersistsLanguageChoice() {
        composeRule.setContent {
            BahiKhataTheme {
                OnboardingScreen(viewModel = viewModel(), onDone = { navigated = true })
            }
        }
        composeRule.onNodeWithText("हिन्दी").performClick()
        composeRule.onNodeWithText("Get Started").performClick()
        // The language is saved on a DataStore (IO) coroutine before onDone
        // runs; waitForIdle() doesn't wait for that, so poll instead.
        composeRule.waitUntil(timeoutMillis = 5_000) { navigated }
        val language = runBlocking {
            PreferencesManager(harness.context).observeLanguage().first()
        }
        assert(language == "hi") { "expected hi, was $language" }
        // Restore English so later tests see default strings.
        runBlocking { PreferencesManager(harness.context).setLanguage("en") }
    }
}
