package com.bahikhata.app.domain.model

/** Staff roles. The app owner (app PIN holder) implicitly has every permission. */
enum class StaffRole {
    MANAGER,
    CASHIER;

    companion object {
        fun fromName(name: String): StaffRole =
            values().firstOrNull { it.name == name } ?: CASHIER
    }
}

enum class Permission {
    RECORD_CASH,
    EDIT_TXN,
    REVERSE_TXN,
    MANAGE_ACCOUNTS,
    MANAGE_STOCK_MASTER,
    ADJUST_STOCK,
    CREATE_INVOICE,
    MANAGE_INVOICE_STATUS,
    VIEW_REPORTS,
    EXPORT_SHARE,
    MANAGE_SETTINGS,
    BACKUP_RESTORE,
    MANAGE_STAFF
}

/** Fixed role → permission matrix. Managers do everything except manage staff. */
fun permissionsOf(role: StaffRole): Set<Permission> = when (role) {
    StaffRole.MANAGER -> Permission.values().toSet() - Permission.MANAGE_STAFF
    StaffRole.CASHIER -> setOf(
        Permission.RECORD_CASH,
        Permission.ADJUST_STOCK,
        Permission.VIEW_REPORTS,
        Permission.EXPORT_SHARE
    )
}

/** Roles a given actor may assign (no privilege escalation). */
fun assignableRoles(actor: ActiveUser): Set<StaffRole> = when (actor) {
    ActiveUser.Owner -> StaffRole.values().toSet()
    is ActiveUser.Staff ->
        if (actor.role == StaffRole.MANAGER) setOf(StaffRole.CASHIER) else emptySet()
    ActiveUser.Locked -> emptySet()
}

data class StaffMember(
    val id: Long = 0,
    val uuid: String,
    val businessId: Long,
    val name: String,
    val phone: String? = null,
    val role: StaffRole = StaffRole.CASHIER,
    val isActive: Boolean = true
)

/** Who is currently using the app. */
sealed interface ActiveUser {
    data object Owner : ActiveUser
    data class Staff(
        val id: Long,
        val name: String,
        val role: StaffRole,
        val businessId: Long
    ) : ActiveUser

    data object Locked : ActiveUser
}

fun ActiveUser.can(permission: Permission): Boolean = when (this) {
    ActiveUser.Owner -> true
    is ActiveUser.Staff -> permissionsOf(role).contains(permission)
    ActiveUser.Locked -> false
}
