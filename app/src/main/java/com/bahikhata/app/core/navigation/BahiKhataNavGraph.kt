package com.bahikhata.app.core.navigation

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBox
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bahikhata.app.R
import com.bahikhata.app.feature.accounts.AccountsScreen
import com.bahikhata.app.feature.accounts.AddEditAccountScreen
import com.bahikhata.app.feature.auth.LockScreen
import com.bahikhata.app.feature.backup.BackupScreen
import com.bahikhata.app.feature.business.BusinessScreen
import com.bahikhata.app.feature.dashboard.DashboardScreen
import com.bahikhata.app.feature.ledger.LedgerScreen
import com.bahikhata.app.feature.onboarding.OnboardingScreen
import com.bahikhata.app.feature.onboarding.SetupPinScreen
import com.bahikhata.app.feature.onboarding.SetupProfileScreen
import com.bahikhata.app.feature.onboarding.SplashScreen
import com.bahikhata.app.feature.payments.UpiScreen
import com.bahikhata.app.feature.reminders.RemindersScreen
import com.bahikhata.app.feature.reports.ReportsScreen
import com.bahikhata.app.feature.auth.ChangePinScreen
import com.bahikhata.app.feature.business.BusinessEditorScreen
import com.bahikhata.app.feature.inventory.InventoryScreen
import com.bahikhata.app.feature.inventory.StockDetailScreen
import com.bahikhata.app.feature.inventory.StockEditorScreen
import com.bahikhata.app.feature.staff.StaffEditorScreen
import com.bahikhata.app.feature.staff.StaffScreen
import com.bahikhata.app.feature.invoices.InvoiceDetailScreen
import com.bahikhata.app.feature.invoices.InvoiceEditorScreen
import com.bahikhata.app.feature.invoices.InvoicesScreen
import com.bahikhata.app.feature.settings.AboutScreen
import com.bahikhata.app.feature.settings.SettingsScreen
import com.bahikhata.app.feature.transactions.AddTransactionScreen
import com.bahikhata.app.feature.transactions.EntriesScreen

private data class BottomItem(val route: String, val labelRes: Int, val icon: ImageVector)

private val bottomItems = listOf(
    BottomItem(Routes.HOME, R.string.home, Icons.Filled.Home),
    BottomItem(Routes.ACCOUNTS, R.string.accounts, Icons.Filled.AccountBox),
    BottomItem(Routes.ENTRIES, R.string.entries, Icons.Filled.List),
    BottomItem(Routes.REPORTS, R.string.reports, Icons.Filled.DateRange),
    BottomItem(Routes.SETTINGS, R.string.settings, Icons.Filled.Settings)
)

private val bottomRoutes = bottomItems.map { it.route }.toSet()

/** Routes shown before sign-in; the re-lock overlay never covers them. */
private val preAuthRoutes = setOf(
    Routes.SPLASH, Routes.ONBOARDING, Routes.SETUP_PROFILE, Routes.SETUP_PIN, Routes.LOCK
)

@Composable
fun BahiKhataNavGraph(
    navController: NavHostController = rememberNavController(),
    openReminders: Boolean = false
) {
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val showBottomBar = currentRoute in bottomRoutes ||
        currentRoute?.startsWith("ledger/") == true

    val appContext = androidx.compose.ui.platform.LocalContext.current
    val lockVm: com.bahikhata.app.feature.auth.AppLockViewModel =
        androidx.hilt.navigation.compose.hiltViewModel()
    val activeUser by lockVm.active.collectAsState()
    // Re-lock overlay: covers the app (keeping the screen underneath alive)
    // whenever the session is locked after the user had signed in.
    val showRelock = activeUser == com.bahikhata.app.domain.model.ActiveUser.Locked &&
        currentRoute != null && currentRoute !in preAuthRoutes && lockVm.lockEnabled()
    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route ||
                                (item.route == Routes.ACCOUNTS &&
                                    currentRoute?.startsWith("ledger/") == true),
                            onClick = {
                                navController.navigate(item.route) {
                                    popUpTo(navController.graph.findStartDestination().id) {
                                        saveState = true
                                    }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.labelRes)) }
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (showBottomBar) {
                FloatingActionButton(
                    onClick = {
                        // On a ledger, a new entry belongs to that account.
                        val ledgerAccount = backStack
                            ?.takeIf { currentRoute?.startsWith("ledger/") == true }
                            ?.arguments?.getLong("accountId")
                            ?.takeIf { it > 0 }
                        navController.navigate(
                            if (ledgerAccount != null) Routes.addTransaction("RECEIVED", ledgerAccount)
                            else Routes.addTransaction("RECEIVED")
                        )
                    }
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                }
            }
        }
    ) { padding ->
        Box(modifier = Modifier.padding(padding)) {
            NavHost(navController = navController, startDestination = Routes.SPLASH) {
                composable(Routes.SPLASH) {
                    SplashScreen(
                        onOnboarding = {
                            navController.navigate(Routes.ONBOARDING) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                        },
                        onLocked = {
                            navController.navigate(Routes.LOCK) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                        },
                        onHome = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                            // Daily due alert tap lands straight on Reminders.
                            if (openReminders) navController.navigate(Routes.REMINDERS)
                        }
                    )
                }
                composable(Routes.ONBOARDING) {
                    OnboardingScreen(
                        onDone = {
                            navController.navigate(Routes.SETUP_PROFILE) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.SETUP_PROFILE) {
                    SetupProfileScreen(
                        onDone = { navController.navigate(Routes.SETUP_PIN) }
                    )
                }
                composable(Routes.SETUP_PIN) {
                    SetupPinScreen(
                        onDone = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.SPLASH) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.LOCK) {
                    LockScreen(
                        onUnlocked = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.LOCK) { inclusive = true }
                            }
                        }
                    )
                }
                composable(Routes.HOME) {
                    DashboardScreen(
                        onAddTransaction = { mode ->
                            navController.navigate(Routes.addTransaction(mode))
                        },
                        onOpenLedger = { id -> navController.navigate(Routes.ledger(id)) },
                        onOpenBusinesses = { navController.navigate(Routes.BUSINESSES) },
                        onOpenReports = { navController.navigate(Routes.REPORTS) },
                        onOpenReminders = { navController.navigate(Routes.REMINDERS) },
                        onOpenInvoices = { navController.navigate(Routes.INVOICES) },
                        onOpenInventory = { navController.navigate(Routes.INVENTORY) }
                    )
                }
                composable(Routes.ACCOUNTS) {
                    AccountsScreen(
                        onOpenLedger = { id -> navController.navigate(Routes.ledger(id)) },
                        onAddAccount = { rel ->
                            navController.navigate(Routes.addAccount(relationship = rel))
                        }
                    )
                }
                composable(
                    route = Routes.ADD_ACCOUNT,
                    arguments = listOf(
                        navArgument("accountId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("relationship") { type = NavType.StringType; defaultValue = "" }
                    )
                ) {
                    AddEditAccountScreen(onDone = { navController.popBackStack() })
                }
                composable(
                    route = Routes.LEDGER,
                    arguments = listOf(navArgument("accountId") { type = NavType.LongType })
                ) { entry ->
                    LedgerScreen(
                        accountId = entry.arguments?.getLong("accountId") ?: -1L,
                        onAddTransaction = { mode, accountId ->
                            navController.navigate(Routes.addTransaction(mode, accountId))
                        },
                        onEditTransaction = { editId ->
                            navController.navigate(Routes.editTransaction(editId))
                        },
                        onArchived = { navController.popBackStack() },
                        onSharePdf = { file ->
                            com.bahikhata.app.core.util.ShareHelper.shareFile(
                                appContext, file, "application/pdf"
                            )
                        },
                        onShareCsv = { file ->
                            com.bahikhata.app.core.util.ShareHelper.shareFile(
                                appContext, file, "text/csv"
                            )
                        }
                    )
                }
                composable(Routes.ENTRIES) {
                    EntriesScreen(
                        onAddTransaction = { mode ->
                            navController.navigate(Routes.addTransaction(mode))
                        },
                        onOpenLedger = { id -> navController.navigate(Routes.ledger(id)) }
                    )
                }
                composable(
                    route = Routes.ADD_TRANSACTION,
                    arguments = listOf(
                        navArgument("mode") { type = NavType.StringType },
                        navArgument("accountId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("editId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) { entry ->
                    AddTransactionScreen(
                        mode = entry.arguments?.getString("mode") ?: "RECEIVED",
                        editId = entry.arguments?.getLong("editId") ?: -1L,
                        onDone = { navController.popBackStack() }
                    )
                }
                composable(Routes.REPORTS) { ReportsScreen() }
                composable(Routes.REMINDERS) { RemindersScreen() }
                composable(Routes.UPI) { UpiScreen() }
                composable(Routes.BACKUP) { BackupScreen() }
                composable(Routes.BUSINESSES) {
                    BusinessScreen(
                        onBusinessSelected = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = true }
                            }
                        },
                        onEditBusiness = { id ->
                            navController.navigate("business_editor?businessId=$id")
                        }
                    )
                }
                composable(
                    route = Routes.BUSINESS_EDITOR,
                    arguments = listOf(
                        navArgument("businessId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) {
                    BusinessEditorScreen(onDone = { navController.popBackStack() })
                }
                composable(Routes.SETTINGS) {
                    SettingsScreen(
                        onOpenBackup = { navController.navigate(Routes.BACKUP) },
                        onOpenUpi = { navController.navigate(Routes.UPI) },
                        onOpenBusinesses = { navController.navigate(Routes.BUSINESSES) },
                        onOpenStaff = { navController.navigate(Routes.STAFF) },
                        onChangePin = { navController.navigate(Routes.CHANGE_PIN) },
                        onOpenAbout = { navController.navigate(Routes.ABOUT) },
                        onOpenAuditLog = { navController.navigate(Routes.AUDIT_LOG) },
                        onLockNow = { lockVm.lockNow() }
                    )
                }
                composable(Routes.CHANGE_PIN) {
                    ChangePinScreen(onDone = { navController.popBackStack() })
                }
                composable(Routes.ABOUT) { AboutScreen() }
                composable(Routes.AUDIT_LOG) {
                    com.bahikhata.app.feature.audit.AuditLogScreen()
                }
                composable(Routes.INVOICES) {
                    InvoicesScreen(
                        onOpenInvoice = { id ->
                            navController.navigate("invoice/$id")
                        },
                        onNewInvoice = { navController.navigate(Routes.INVOICE_EDITOR) }
                    )
                }
                composable(
                    route = Routes.INVOICE_EDITOR,
                    arguments = listOf(
                        navArgument("accountId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("invoiceId") { type = NavType.LongType; defaultValue = -1L },
                        navArgument("creditFor") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) {
                    InvoiceEditorScreen(
                        onSaved = { id ->
                            navController.navigate("invoice/$id") {
                                popUpTo(Routes.INVOICES) { inclusive = false }
                            }
                        }
                    )
                }
                composable(
                    route = Routes.INVOICE,
                    arguments = listOf(navArgument("invoiceId") { type = NavType.LongType })
                ) {
                    InvoiceDetailScreen(
                        onEdit = { id -> navController.navigate(Routes.editInvoice(id)) },
                        onCreditNote = { id -> navController.navigate(Routes.creditNote(id)) },
                        onOpenInvoice = { id -> navController.navigate("invoice/$id") },
                        onSharePdf = { file ->
                            com.bahikhata.app.core.util.ShareHelper.shareFile(
                                appContext, file, "application/pdf"
                            )
                        }
                    )
                }
                composable(Routes.INVENTORY) {
                    InventoryScreen(
                        onOpenItem = { id -> navController.navigate("stock/$id") },
                        onNewItem = { navController.navigate(Routes.STOCK_EDITOR) }
                    )
                }
                composable(
                    route = Routes.STOCK_EDITOR,
                    arguments = listOf(
                        navArgument("itemId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) {
                    StockEditorScreen(onDone = { navController.popBackStack() })
                }
                composable(
                    route = Routes.STOCK_ITEM,
                    arguments = listOf(navArgument("itemId") { type = NavType.LongType })
                ) {
                    StockDetailScreen(
                        onArchived = { navController.popBackStack() }
                    )
                }
                composable(Routes.STAFF) {
                    StaffScreen(
                        onOpenStaff = { id -> navController.navigate("staff_editor?staffId=$id") },
                        onNewStaff = { navController.navigate(Routes.STAFF_EDITOR) }
                    )
                }
                composable(
                    route = Routes.STAFF_EDITOR,
                    arguments = listOf(
                        navArgument("staffId") { type = NavType.LongType; defaultValue = -1L }
                    )
                ) {
                    StaffEditorScreen(onDone = { navController.popBackStack() })
                }
            }
        }
    }

    // Apply persisted language once at startup.
    val settingsViewModel: com.bahikhata.app.feature.settings.SettingsViewModel = hiltViewModel()
    val language by settingsViewModel.language.collectAsState()
    LaunchedEffect(language) {
        com.bahikhata.app.core.localization.LocaleHelper.applyLanguage(appContext, language)
    }
    if (showRelock) {
        val authVm: com.bahikhata.app.feature.auth.AuthViewModel =
            androidx.hilt.navigation.compose.hiltViewModel(key = "relock")
        androidx.compose.runtime.LaunchedEffect(Unit) { authVm.reset() }
        val activity = appContext as? android.app.Activity
        androidx.activity.compose.BackHandler { activity?.moveTaskToBack(true) }
        androidx.compose.material3.Surface(modifier = Modifier.fillMaxSize()) {
            com.bahikhata.app.feature.auth.LockScreen(viewModel = authVm, onUnlocked = {})
        }
    }
    }
}
