package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.util.UpiHelper
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.repository.BusinessRepository
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Per-business UPI config round-trips through business_settings and is
 * validated before it is stored.
 */
@RunWith(AndroidJUnit4::class)
class BusinessSettingsTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var businesses: BusinessRepository
    private var businessId: Long = 0L

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        businesses = BusinessRepositoryImpl(db)
        businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "UPI Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun saveAndLoadUpiConfig(): Unit = runBlocking {
        assertNull(businesses.getUpiConfig(businessId))

        val saved = businesses.saveUpiConfig(businessId, "shop@upi", "UPI Shop")
        assertTrue(saved is Result.Success)

        val config = businesses.getUpiConfig(businessId)!!
        assertEquals("shop@upi", config.upiId)
        assertEquals("UPI Shop", config.merchantName)
    }

    @Test
    fun overwriteKeepsLatestConfig(): Unit = runBlocking {
        businesses.saveUpiConfig(businessId, "old@upi", "Old Name")
        businesses.saveUpiConfig(businessId, "new@ybl", "New Name")

        val config = businesses.getUpiConfig(businessId)!!
        assertEquals("new@ybl", config.upiId)
        assertEquals("New Name", config.merchantName)
    }

    @Test
    fun invalidUpiIdAndMissingBusinessRejected(): Unit = runBlocking {
        val bad = businesses.saveUpiConfig(businessId, "not-an-id", "Name")
        assertTrue(bad is Result.Error)
        assertNull(businesses.getUpiConfig(businessId))

        val missing = businesses.saveUpiConfig(999_999L, "shop@upi", "Name")
        assertTrue(missing is Result.Error)
    }

    @Test
    fun outboxCapturesBusinessCreate(): Unit = runBlocking {
        suspend fun businessCreates() = db.syncDao().pending(50)
            .count { it.entityType == "BUSINESS" && it.operation == "CREATE" }
        val before = businessCreates()
        businesses.saveBusiness(
            com.bahikhata.app.domain.model.Business(
                uuid = java.util.UUID.randomUUID().toString(),
                userId = 0L,
                name = "Outbox Shop 2",
                mode = com.bahikhata.app.domain.model.BusinessMode.BUSINESS
            )
        )
        assertEquals(before + 1, businessCreates())
        // UPI/prefs-only writes intentionally emit no event; the owning
        // business row already identifies the workspace to the future sync.
        val totalBefore = db.syncDao().pending(50).size
        businesses.saveUpiConfig(businessId, "shop@upi", "Shop")
        assertEquals(totalBefore, db.syncDao().pending(50).size)
    }

    @Test
    fun merchantNameFallsBackToBusinessName(): Unit = runBlocking {
        businesses.saveUpiConfig(businessId, "shop@upi", "   ")
        val config = businesses.getUpiConfig(businessId)!!
        assertEquals("UPI Shop", config.merchantName)
    }

    @Test
    fun businessPrefsRoundTripAndValidation(): Unit = runBlocking {
        val defaults = businesses.getBusinessPrefs(businessId)
        assertEquals("INR", defaults.currencyCode)
        assertEquals("dd MMM yyyy", defaults.dateFormat)
        assertEquals(4, defaults.fyStartMonth)

        val saved = businesses.saveBusinessPrefs(
            businessId,
            com.bahikhata.app.domain.model.BusinessPrefs(
                currencyCode = "USD",
                dateFormat = "MM/dd/yyyy",
                fyStartMonth = 1,
                defaultPaymentMode = com.bahikhata.app.domain.model.PaymentMode.UPI
            )
        )
        assertTrue(saved is Result.Success)
        val loaded = businesses.getBusinessPrefs(businessId)
        assertEquals("USD", loaded.currencyCode)
        assertEquals("MM/dd/yyyy", loaded.dateFormat)
        assertEquals(1, loaded.fyStartMonth)
        assertEquals(
            com.bahikhata.app.domain.model.PaymentMode.UPI,
            loaded.defaultPaymentMode
        )

        // Business row currency stays in sync for PDF export.
        assertEquals("USD", db.businessDao().getById(businessId)!!.currencyCode)

        val badCurrency = businesses.saveBusinessPrefs(
            businessId, loaded.copy(currencyCode = "XYZ")
        )
        assertTrue(badCurrency is Result.Error)
        val badFormat = businesses.saveBusinessPrefs(
            businessId, loaded.copy(dateFormat = "nonsense")
        )
        assertTrue(badFormat is Result.Error)
        val badMonth = businesses.saveBusinessPrefs(
            businessId, loaded.copy(fyStartMonth = 13)
        )
        assertTrue(badMonth is Result.Error)

        // Rejected writes leave the stored prefs untouched.
        assertEquals("USD", businesses.getBusinessPrefs(businessId).currencyCode)
    }

    @Test
    fun upiUriCarriesAllFields() {
        val uri = UpiHelper.buildUpiUri("shop@upi", "ABC Store", "150.50", "Dues")
        org.junit.Assert.assertEquals("upi", uri.scheme)
        org.junit.Assert.assertEquals("pay", uri.authority)
        org.junit.Assert.assertEquals("shop@upi", uri.getQueryParameter("pa"))
        org.junit.Assert.assertEquals("ABC Store", uri.getQueryParameter("pn"))
        org.junit.Assert.assertEquals("150.50", uri.getQueryParameter("am"))
        org.junit.Assert.assertEquals("INR", uri.getQueryParameter("cu"))
        org.junit.Assert.assertEquals("Dues", uri.getQueryParameter("tn"))
    }
}
