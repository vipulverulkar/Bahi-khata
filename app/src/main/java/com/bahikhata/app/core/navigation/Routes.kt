package com.bahikhata.app.core.navigation

object Routes {
    const val SPLASH = "splash"
    const val ONBOARDING = "onboarding"
    const val SETUP_PROFILE = "setup_profile"
    const val SETUP_PIN = "setup_pin"
    const val LOCK = "lock"

    const val HOME = "home"
    const val ACCOUNTS = "accounts"
    const val ENTRIES = "entries"
    const val REPORTS = "reports"
    const val SETTINGS = "settings"

    const val BUSINESSES = "businesses"
    const val ADD_ACCOUNT = "add_account?accountId={accountId}&relationship={relationship}"
    const val LEDGER = "ledger/{accountId}"
    const val ADD_TRANSACTION = "add_transaction/{mode}?accountId={accountId}&editId={editId}"
    const val REMINDERS = "reminders"
    const val UPI = "upi"
    const val BACKUP = "backup"
    const val CHANGE_PIN = "change_pin"
    const val ABOUT = "about"
    const val AUDIT_LOG = "audit_log"
    const val INVOICES = "invoices"
    const val INVOICE_EDITOR = "invoice_editor?accountId={accountId}&invoiceId={invoiceId}&creditFor={creditFor}"
    const val INVOICE = "invoice/{invoiceId}"
    const val INVENTORY = "inventory"
    const val STOCK_EDITOR = "stock_editor?itemId={itemId}"
    const val STOCK_ITEM = "stock/{itemId}"
    const val STAFF = "staff"
    const val STAFF_EDITOR = "staff_editor?staffId={staffId}"
    const val BUSINESS_EDITOR = "business_editor?businessId={businessId}"

    fun ledger(accountId: Long) = "ledger/$accountId"
    fun editInvoice(invoiceId: Long) = "invoice_editor?accountId=-1&invoiceId=$invoiceId&creditFor=-1"
    fun creditNote(invoiceId: Long) = "invoice_editor?accountId=-1&invoiceId=-1&creditFor=$invoiceId"
    fun addTransaction(mode: String, accountId: Long? = null) =
        "add_transaction/$mode?accountId=${accountId ?: -1}&editId=-1"

    fun editTransaction(editId: Long) =
        "add_transaction/RECEIVED?accountId=-1&editId=$editId"

    fun addAccount(accountId: Long? = null, relationship: String? = null): String {
        val id = accountId?.toString() ?: "-1"
        val rel = relationship ?: ""
        return "add_account?accountId=$id&relationship=$rel"
    }
}
