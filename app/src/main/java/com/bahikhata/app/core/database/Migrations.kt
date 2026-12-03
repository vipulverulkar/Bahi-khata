package com.bahikhata.app.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 -> v2: GST invoicing tables. Exact statements mirror the exported
 * v2 schema (app/schemas/.../2.json) so validation passes.
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `invoices` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uuid` TEXT NOT NULL, " +
                "`businessId` INTEGER NOT NULL, " +
                "`accountId` INTEGER, " +
                "`invoiceNumber` TEXT NOT NULL, " +
                "`financialYear` TEXT NOT NULL, " +
                "`sequence` INTEGER NOT NULL, " +
                "`issueDate` INTEGER NOT NULL, " +
                "`dueDate` INTEGER, " +
                "`placeOfSupply` TEXT, " +
                "`isInterState` INTEGER NOT NULL, " +
                "`subtotalMinor` INTEGER NOT NULL, " +
                "`taxMinor` INTEGER NOT NULL, " +
                "`grandTotalMinor` INTEGER NOT NULL, " +
                "`roundOffMinor` INTEGER NOT NULL, " +
                "`notes` TEXT, " +
                "`status` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`businessId`) REFERENCES `businesses`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT , " +
                "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_invoices_businessId` " +
                "ON `invoices` (`businessId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_invoices_businessId_financialYear_sequence` " +
                "ON `invoices` (`businessId`, `financialYear`, `sequence`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_invoices_businessId_issueDate` " +
                "ON `invoices` (`businessId`, `issueDate`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_invoices_accountId` " +
                "ON `invoices` (`accountId`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_invoices_uuid` " +
                "ON `invoices` (`uuid`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `invoice_items` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`invoiceId` INTEGER NOT NULL, " +
                "`description` TEXT NOT NULL, " +
                "`hsnCode` TEXT, " +
                "`quantityMilli` INTEGER NOT NULL, " +
                "`rateMinor` INTEGER NOT NULL, " +
                "`gstRateBps` INTEGER NOT NULL, " +
                "`lineTotalMinor` INTEGER NOT NULL, " +
                "FOREIGN KEY(`invoiceId`) REFERENCES `invoices`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_invoice_items_invoiceId` " +
                "ON `invoice_items` (`invoiceId`)"
        )
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sync_outbox` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uuid` TEXT NOT NULL, " +
                "`businessId` INTEGER, " +
                "`entityType` TEXT NOT NULL, " +
                "`entityUuid` TEXT NOT NULL, " +
                "`operation` TEXT NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`attemptCount` INTEGER NOT NULL)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sync_outbox_businessId` " +
                "ON `sync_outbox` (`businessId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sync_outbox_createdAt` " +
                "ON `sync_outbox` (`createdAt`)"
        )
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `staff` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uuid` TEXT NOT NULL, " +
                "`businessId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`phone` TEXT, " +
                "`role` TEXT NOT NULL, " +
                "`pinHash` TEXT NOT NULL, " +
                "`pinSalt` TEXT NOT NULL, " +
                "`isActive` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`businessId`) REFERENCES `businesses`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_staff_businessId` " +
                "ON `staff` (`businessId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_staff_businessId_name` " +
                "ON `staff` (`businessId`, `name`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_staff_uuid` " +
                "ON `staff` (`uuid`)"
        )
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `stock_items` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`uuid` TEXT NOT NULL, " +
                "`businessId` INTEGER NOT NULL, " +
                "`name` TEXT NOT NULL, " +
                "`sku` TEXT, " +
                "`unit` TEXT NOT NULL, " +
                "`quantityMilli` INTEGER NOT NULL, " +
                "`reorderLevelMilli` INTEGER NOT NULL, " +
                "`saleRateMinor` INTEGER NOT NULL, " +
                "`notes` TEXT, " +
                "`isActive` INTEGER NOT NULL, " +
                "`createdAt` INTEGER NOT NULL, " +
                "`updatedAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`businessId`) REFERENCES `businesses`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_items_businessId` " +
                "ON `stock_items` (`businessId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_items_businessId_name` " +
                "ON `stock_items` (`businessId`, `name`)"
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_stock_items_uuid` " +
                "ON `stock_items` (`uuid`)"
        )
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `stock_movements` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`itemId` INTEGER NOT NULL, " +
                "`deltaMilli` INTEGER NOT NULL, " +
                "`resultingMilli` INTEGER NOT NULL, " +
                "`reason` TEXT, " +
                "`createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`itemId`) REFERENCES `stock_items`(`id`) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE )"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_movements_itemId` " +
                "ON `stock_movements` (`itemId`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_stock_movements_itemId_createdAt` " +
                "ON `stock_movements` (`itemId`, `createdAt`)"
        )
    }
}

/**
 * v5 -> v6: who recorded each entry, audit actor, invoice <-> stock link,
 * credit notes, and account due dates. Additive columns only.
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `createdByStaffId` INTEGER")
        db.execSQL("ALTER TABLE `transactions` ADD COLUMN `createdBy` TEXT")
        db.execSQL("ALTER TABLE `audit_log` ADD COLUMN `actor` TEXT")
        db.execSQL("ALTER TABLE `invoices` ADD COLUMN `kind` TEXT NOT NULL DEFAULT 'INVOICE'")
        db.execSQL("ALTER TABLE `invoices` ADD COLUMN `originalInvoiceId` INTEGER")
        db.execSQL("ALTER TABLE `invoice_items` ADD COLUMN `stockItemId` INTEGER")
        db.execSQL("ALTER TABLE `accounts` ADD COLUMN `dueDate` INTEGER")
    }
}
