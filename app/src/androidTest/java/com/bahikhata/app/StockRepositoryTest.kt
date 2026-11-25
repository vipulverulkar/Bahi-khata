package com.bahikhata.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.bahikhata.app.core.common.Result
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.StockRepositoryImpl
import com.bahikhata.app.domain.model.Business
import com.bahikhata.app.domain.model.BusinessMode
import com.bahikhata.app.domain.model.StockItem
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.StockRepository
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Stock master data, adjustments with audit trail, and validation guards.
 */
@RunWith(AndroidJUnit4::class)
class StockRepositoryTest {

    private lateinit var db: BahiKhataDatabase
    private lateinit var stock: StockRepository
    private lateinit var businesses: BusinessRepository
    private var businessId: Long = 0L

    @Before
    fun setup(): Unit = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, BahiKhataDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        stock = StockRepositoryImpl(db)
        businesses = BusinessRepositoryImpl(db)
        businessId = (businesses.saveBusiness(
            Business(
                uuid = UUID.randomUUID().toString(),
                userId = 0L,
                name = "Stock Shop",
                mode = BusinessMode.BUSINESS
            )
        ) as Result.Success).data
    }

    @After
    fun teardown() {
        db.close()
    }

    private suspend fun newItem(name: String = "Rice Bag", qty: Long = 10_000L): Long {
        val id = (stock.saveItem(
            StockItem(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = name,
                unit = "pcs",
                quantityMilli = 0L,
                reorderLevelMilli = 2_000L
            )
        ) as Result.Success).data
        // Opening stock through a proper movement.
        assertTrue(stock.adjustStock(id, qty, "opening") is Result.Success)
        return id
    }

    @Test
    fun adjustUpdatesQuantityAndLogsMovement(): Unit = runBlocking {
        val id = newItem(qty = 10_000L)
        assertTrue(stock.adjustStock(id, 5_000L, "purchase") is Result.Success)
        assertTrue(stock.adjustStock(id, -3_000L, "sale") is Result.Success)

        val item = stock.getItem(id)!!
        assertEquals(12_000L, item.quantityMilli)
        assertTrue(item.isLowStock.not())

        val moves = stock.movements(id)
        assertEquals(3, moves.size)
        assertEquals(12_000L, moves[0].resultingMilli)
    }

    @Test
    fun negativeStockRejectedAndZeroDeltaRejected(): Unit = runBlocking {
        val id = newItem(qty = 1_000L)
        assertTrue(stock.adjustStock(id, -2_000L, "oversell") is Result.Error)
        assertTrue(stock.adjustStock(id, 0L, "noop") is Result.Error)
        assertEquals(1_000L, stock.getItem(id)!!.quantityMilli)
        assertTrue(stock.getItem(id)!!.isLowStock)
    }

    @Test
    fun lowStockListsOnlyDepletedItems(): Unit = runBlocking {
        newItem("Plenty", qty = 50_000L)
        newItem("Scarce", qty = 1_000L)
        val low = stock.lowStock(businessId)
        assertEquals(1, low.size)
        assertEquals("Scarce", low[0].name)
    }

    @Test
    fun invalidItemsRejected(): Unit = runBlocking {
        val blank = stock.saveItem(
            StockItem(
                uuid = UUID.randomUUID().toString(),
                businessId = businessId,
                name = "  "
            )
        )
        assertTrue(blank is Result.Error)

        val missing = stock.adjustStock(999_999L, 1000L, null)
        assertTrue(missing is Result.Error)
    }

    @Test
    fun archiveHidesItemButKeepsHistory(): Unit = runBlocking {
        val id = newItem()
        assertTrue(stock.archiveItem(id) is Result.Success)
        assertEquals(0, stock.observeItems(businessId).first().size)
        // Movements survive archival.
        assertEquals(1, stock.movements(id).size)
    }
}
