package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.StaffRepositoryImpl
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.StaffRole
import com.bahikhata.app.domain.model.assignableRoles
import com.bahikhata.app.domain.model.ActiveUser
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.StaffRepository
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Staff CRUD, PIN verification, role ceilings and business isolation. */
@RunWith(AndroidJUnit4::class)
class StaffRepositoryTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var staff: StaffRepository
    private lateinit var businesses: BusinessRepository
    private var businessId: Long = 0L

    private val owner = ActiveUser.Owner
    private val manager = ActiveUser.Staff(0L, "M", StaffRole.MANAGER, 0L)

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        staff = StaffRepositoryImpl(db)
        businesses = BusinessRepositoryImpl(db)
        businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Staff Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun createAndVerifyPin(): Unit = runBlocking {
        val id = (staff.createStaff(
            businessId, "Mohan", "+9112345", StaffRole.MANAGER, "4321",
            assignableRoles(owner)
        ) as Result.Success).data

        assertTrue(staff.verifyPin(id, "4321"))
        assertFalse(staff.verifyPin(id, "0000"))
        assertFalse(staff.verifyPin(999_999L, "4321"))
    }

    @Test
    fun roleCeilingEnforced(): Unit = runBlocking {
        // A manager cannot create another manager.
        val denied = staff.createStaff(
            businessId, "Sneaky", null, StaffRole.MANAGER, "1111",
            assignableRoles(manager)
        )
        assertTrue(denied is Result.Error)

        // ...but can create a cashier.
        val allowed = staff.createStaff(
            businessId, "Cashier", null, StaffRole.CASHIER, "2222",
            assignableRoles(manager)
        )
        assertTrue(allowed is Result.Success)
    }

    @Test
    fun invalidPinsRejected(): Unit = runBlocking {
        assertTrue(
            staff.createStaff(
                businessId, "NoPin", null, StaffRole.CASHIER, "12",
                assignableRoles(owner)
            ) is Result.Error
        )
        assertTrue(
            staff.createStaff(
                businessId, "Alpha", null, StaffRole.CASHIER, "abcd",
                assignableRoles(owner)
            ) is Result.Error
        )
    }

    @Test
    fun resetPinAndArchive(): Unit = runBlocking {
        val id = (staff.createStaff(
            businessId, "Rita", null, StaffRole.CASHIER, "1111",
            assignableRoles(owner)
        ) as Result.Success).data

        assertTrue(staff.resetPin(id, "9999") is Result.Success)
        assertTrue(staff.verifyPin(id, "9999"))
        assertFalse(staff.verifyPin(id, "1111"))

        assertTrue(staff.archiveStaff(id) is Result.Success)
        assertTrue(staff.observeStaff(businessId).first().isEmpty())
        // Archived staff cannot sign in.
        assertFalse(staff.verifyPin(id, "9999"))
    }

    @Test
    fun staffIsolatedPerBusiness(): Unit = runBlocking {
        staff.createStaff(
            businessId, "Local", null, StaffRole.CASHIER, "1111",
            assignableRoles(owner)
        )
        val other = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Other Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data

        assertEquals(1, staff.observeStaff(businessId).first().size)
        assertEquals(0, staff.observeStaff(other).first().size)
    }
}
