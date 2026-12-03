package com.bahikhata.app.domain.model

/**
 * Who is acting right now. Repositories check permissions against it, so a
 * staff member can't do through the data layer what the UI hides from them.
 */
fun interface ActorSource {
    fun current(): ActiveUser

    companion object {
        /** Full rights; for tests and internal tools that run as the owner. */
        val OWNER = ActorSource { ActiveUser.Owner }
    }
}

/** Thrown when the signed-in user lacks a permission (or is locked out). */
class PermissionDeniedException(message: String) : IllegalStateException(message)

/** Stored "who did it" values (transactions.createdBy, audit_log.actor). */
object ActorLabel {
    const val OWNER = "OWNER"
    const val SYSTEM = "SYSTEM"
}

fun ActorSource.require(permission: Permission) {
    if (!current().can(permission)) {
        throw PermissionDeniedException("You don't have permission to do this")
    }
}

/** Staff are tied to one business; they may only touch that business's data. */
fun ActorSource.requireBusiness(businessId: Long) {
    val user = current()
    if (user is ActiveUser.Staff && user.businessId != businessId) {
        throw PermissionDeniedException("You don't have permission to do this")
    }
}

/** Value to store as the author of a change. */
fun ActorSource.label(): String = when (val user = current()) {
    ActiveUser.Owner -> ActorLabel.OWNER
    is ActiveUser.Staff -> user.name
    ActiveUser.Locked -> ActorLabel.SYSTEM
}

fun ActorSource.staffId(): Long? = (current() as? ActiveUser.Staff)?.id
