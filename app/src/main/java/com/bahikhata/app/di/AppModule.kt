package com.bahikhata.app.di

import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.bahikhata.app.core.database.BahiKhataDatabase
import com.bahikhata.app.core.database.MIGRATION_1_2
import com.bahikhata.app.core.database.MIGRATION_2_3
import com.bahikhata.app.core.database.MIGRATION_3_4
import com.bahikhata.app.core.database.MIGRATION_4_5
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
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .build()

    @Provides
    @Singleton
    fun provideAccountRepository(db: BahiKhataDatabase): AccountRepository =
        AccountRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideTransactionRepository(db: BahiKhataDatabase): TransactionRepository =
        TransactionRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideBusinessRepository(db: BahiKhataDatabase): BusinessRepository =
        BusinessRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideSettingsRepository(prefs: PreferencesManager): SettingsRepository =
        SettingsRepositoryImpl(prefs)

    @Provides
    @Singleton
    fun provideInvoiceRepository(db: BahiKhataDatabase): InvoiceRepository =
        InvoiceRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideStockRepository(db: BahiKhataDatabase): StockRepository =
        StockRepositoryImpl(db)

    @Provides
    @Singleton
    fun provideStaffRepository(db: BahiKhataDatabase): StaffRepository =
        StaffRepositoryImpl(db)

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
