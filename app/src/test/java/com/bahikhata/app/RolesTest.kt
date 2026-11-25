package com.bahikhata.app

import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.model.Permission
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.assignableRoles
import com.bahikhata.app.domain.model.can
import com.bahikhata.app.domain.model.permissionsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RolesTest {

    @Test
    fun `manager has everything except staff management`() {
        val perms = permissionsOf(StaffRole.MANAGER)
        assertEquals(Permission.values().toSet() - Permission.MANAGE_STAFF, perms)
    }

    @Test
    fun `cashier is limited to recording, viewing and adjusting stock`() {
        val perms = permissionsOf(StaffRole.CASHIER)
        assertTrue(perms.contains(Permission.RECORD_CASH))
        assertTrue(perms.contains(Permission.ADJUST_STOCK))
        assertTrue(perms.contains(Permission.VIEW_REPORTS))
        assertTrue(perms.contains(Permission.EXPORT_SHARE))
        assertFalse(perms.contains(Permission.EDIT_TXN))
        assertFalse(perms.contains(Permission.REVERSE_TXN))
        assertFalse(perms.contains(Permission.MANAGE_ACCOUNTS))
        assertFalse(perms.contains(Permission.MANAGE_STAFF))
        assertFalse(perms.contains(Permission.CREATE_INVOICE))
        assertFalse(perms.contains(Permission.BACKUP_RESTORE))
    }

    @Test
    fun `owner allows everything and locked allows nothing`() {
        for (permission in Permission.values()) {
            assertTrue(ActiveUser.Owner.can(permission))
            assertFalse(ActiveUser.Locked.can(permission))
        }
    }

    @Test
    fun `staff can mirrors role matrix`() {
        val cashier = ActiveUser.Staff(1L, "C", StaffRole.CASHIER, 1L)
        assertTrue(cashier.can(Permission.RECORD_CASH))
        assertFalse(cashier.can(Permission.MANAGE_ACCOUNTS))
        val manager = ActiveUser.Staff(2L, "M", StaffRole.MANAGER, 1L)
        assertTrue(manager.can(Permission.CREATE_INVOICE))
        assertFalse(manager.can(Permission.MANAGE_STAFF))
    }

    @Test
    fun `role assignment cannot escalate`() {
        assertEquals(
            StaffRole.values().toSet(),
            assignableRoles(ActiveUser.Owner)
        )
        val manager = ActiveUser.Staff(2L, "M", StaffRole.MANAGER, 1L)
        assertEquals(setOf(StaffRole.CASHIER), assignableRoles(manager))
        val cashier = ActiveUser.Staff(1L, "C", StaffRole.CASHIER, 1L)
        assertTrue(assignableRoles(cashier).isEmpty())
        assertTrue(assignableRoles(ActiveUser.Locked).isEmpty())
    }
}
