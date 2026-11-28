package com.bahikhata.app.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.security.StaffSession
import com.bahikhata.app.core.database.MIGRATION_1_2
import com.bahikhata.app.core.database.MIGRATION_2_3
import com.bahikhata.app.core.database.MIGRATION_3_4
import com.bahikhata.app.core.database.MIGRATION_4_5
import com.bahikhata.app.core.database.MIGRATION_5_6
import com.bahikhata.app.core.datastore.PreferencesManager
import com.bahikhata.app.core.security.BiometricHelper
import com.bahikhata.app.core.security.PinManager
import com.bahikhata.app.data.repository.AccountRepositoryImpl
import com.bahikhata.app.data.repository.BusinessRepositoryImpl
import com.bahikhata.app.data.repository.InvoiceRepositoryImpl
import com.bahikhata.app.data.repository.SettingsRepositoryImpl
import com.bahikhata.app.data.repository.StaffRepositoryImpl
import com.bahikhata.app.data.repository.StockRepositoryImpl
import com.bahikhata.app.data.repository.SyncRepositoryImpl
import com.bahikhata.app.data.repository.TransactionRepositoryImpl
import com.bahikhata.app.domain.repository.AccountRepository
import com.bahikhata.app.domain.repository.BusinessRepository
import com.bahikhata.app.domain.repository.InvoiceRepository
import com.bahikhata.app.domain.repository.SettingsRepository
import com.bahikhata.app.domain.repository.StaffRepository
import com.bahikhata.app.domain.repository.StockRepository
import com.bahikhata.app.domain.repository.SyncRepository
import com.bahikhata.app.domain.repository.TransactionRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): BahiKhataDatabase =
        Room.databaseBuilder(context, BahiKhataDatabase::class.java, BahiKhataDatabase.NAME)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
            .build()

    @Provides
    @Singleton
    fun provideAccountRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): AccountRepository =
        AccountRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideTransactionRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): TransactionRepository =
        TransactionRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideBusinessRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): BusinessRepository =
        BusinessRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideSettingsRepository(prefs: PreferencesManager): SettingsRepository =
        SettingsRepositoryImpl(prefs)

    @Provides
    @Singleton
    fun provideInvoiceRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): InvoiceRepository =
        InvoiceRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideStockRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): StockRepository =
        StockRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideStaffRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): StaffRepository =
        StaffRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideAuditRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): com.bahikhata.app.domain.repository.AuditRepository =
        com.bahikhata.app.data.repository.AuditRepositoryImpl(db, session)

    @Provides
    @Singleton
    fun provideReminderRepository(
        db: BahiKhataDatabase,
        session: StaffSession
    ): com.bahikhata.app.domain.repository.ReminderRepository =
        com.bahikhata.app.data.repository.ReminderRepositoryImpl(db, session)

    @Provides
    fun provideActorSource(session: StaffSession): com.bahikhata.app.domain.model.ActorSource =
        session

    @Provides
    @Singleton
    fun provideSyncRepository(db: BahiKhataDatabase): SyncRepository =
        SyncRepositoryImpl(db)

    @Provides
    @Singleton
    fun providePreferencesManager(
        @ApplicationContext context: Context
    ): PreferencesManager = PreferencesManager(context)

    @Provides
    @Singleton
    fun providePinManager(@ApplicationContext context: Context): PinManager =
        PinManager(context)

    @Provides
    @Singleton
    fun provideBiometricHelper(@ApplicationContext context: Context): BiometricHelper =
        BiometricHelper(context)

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)
}
