package com.example.di

import android.content.Context
import androidx.room.Room
import com.example.core.common.AndroidConnectivityObserver
import com.example.core.common.ConnectivityObserver
import com.example.core.database.SeoStudioDatabase
import com.example.core.database.dao.AccountDao
import com.example.core.database.dao.AiHistoryDao
import com.example.core.database.dao.ArticleDao
import com.example.core.database.dao.PublishingDao
import com.example.core.database.dao.SeoReportDao
import com.example.core.database.dao.UserSettingsDao
import com.example.core.database.migration.DatabaseMigrations
import com.example.core.security.AndroidKeystoreCryptoManager
import com.example.core.security.CredentialVault
import com.example.core.security.CryptoManager
import com.example.core.security.EncryptedCredentialVault
import com.example.data.remote.ai.AiApiService
import com.example.data.remote.ai.DefaultFirebaseIdTokenProvider
import com.example.data.remote.ai.FirebaseIdTokenProvider
import com.example.data.remote.blogger.BloggerApiService
import com.example.data.remote.wordpress.WordPressApiService
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class AppBindingsModule {

    @Binds
    @Singleton
    abstract fun bindConnectivityObserver(
        impl: AndroidConnectivityObserver
    ): ConnectivityObserver

    @Binds
    @Singleton
    abstract fun bindCryptoManager(
        impl: AndroidKeystoreCryptoManager
    ): CryptoManager

    @Binds
    @Singleton
    abstract fun bindCredentialVault(
        impl: EncryptedCredentialVault
    ): CredentialVault

    @Binds
    @Singleton
    abstract fun bindFirebaseIdTokenProvider(
        impl: DefaultFirebaseIdTokenProvider
    ): FirebaseIdTokenProvider
}

@Module
@InstallIn(SingletonComponent::class)
object AppProvidesModule {

    @Provides
    @Singleton
    fun provideFirebaseAuth(): FirebaseAuth = Firebase.auth

    @Provides
    @Singleton
    fun provideFirebaseFirestore(@ApplicationContext context: Context): FirebaseFirestore =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): SeoStudioDatabase {
        return Room.databaseBuilder(
            context,
            SeoStudioDatabase::class.java,
            "seo_studio.db"
        )
            .addMigrations(
                DatabaseMigrations.MIGRATION_1_2,
                DatabaseMigrations.MIGRATION_2_3
            )
            .build()
    }

    @Provides fun provideArticleDao(db: SeoStudioDatabase): ArticleDao = db.articleDao()
    @Provides fun provideSeoReportDao(db: SeoStudioDatabase): SeoReportDao = db.seoReportDao()
    @Provides fun provideAccountDao(db: SeoStudioDatabase): AccountDao = db.accountDao()
    @Provides fun providePublishingDao(db: SeoStudioDatabase): PublishingDao = db.publishingDao()
    @Provides fun provideUserSettingsDao(db: SeoStudioDatabase): UserSettingsDao = db.userSettingsDao()
    @Provides fun provideAiHistoryDao(db: SeoStudioDatabase): AiHistoryDao = db.aiHistoryDao()

    @Provides
    @Singleton
    fun provideMoshi(): Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
            redactHeader("Authorization")
            redactHeader("Cookie")
        }
        return OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideRetrofit(okHttpClient: OkHttpClient, moshi: Moshi): Retrofit {
        return Retrofit.Builder()
            .baseUrl("https://www.googleapis.com/")
            .client(okHttpClient)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
    }

    @Provides
    @Singleton
    fun provideBloggerApiService(retrofit: Retrofit): BloggerApiService =
        retrofit.create(BloggerApiService::class.java)

    @Provides
    @Singleton
    fun provideWordPressApiService(retrofit: Retrofit): WordPressApiService =
        retrofit.create(WordPressApiService::class.java)

    @Provides
    @Singleton
    fun provideAiApiService(retrofit: Retrofit): AiApiService =
        retrofit.create(AiApiService::class.java)
}
