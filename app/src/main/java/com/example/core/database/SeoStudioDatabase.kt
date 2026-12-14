package com.example.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.core.database.converter.Converters
import com.example.core.database.dao.AccountDao
import com.example.core.database.dao.AiHistoryDao
import com.example.core.database.dao.ArticleDao
import com.example.core.database.dao.PublishingDao
import com.example.core.database.dao.SeoReportDao
import com.example.core.database.dao.UserSettingsDao
import com.example.core.database.entity.AiGenerationHistoryEntity
import com.example.core.database.entity.ArticleEntity
import com.example.core.database.entity.ArticleRevisionEntity
import com.example.core.database.entity.BlogAccountEntity
import com.example.core.database.entity.BlogDestinationEntity
import com.example.core.database.entity.CategoryEntity
import com.example.core.database.entity.KeywordEntity
import com.example.core.database.entity.MediaEntity
import com.example.core.database.entity.PublishingHistoryEntity
import com.example.core.database.entity.SeoCheckResultEntity
import com.example.core.database.entity.SeoReportEntity
import com.example.core.database.entity.SyncQueueEntity
import com.example.core.database.entity.TagEntity
import com.example.core.database.entity.UserSettingsEntity

@Database(
    entities = [
        ArticleEntity::class,
        ArticleRevisionEntity::class,
        SeoReportEntity::class,
        SeoCheckResultEntity::class,
        KeywordEntity::class,
        MediaEntity::class,
        BlogAccountEntity::class,
        BlogDestinationEntity::class,
        CategoryEntity::class,
        TagEntity::class,
        PublishingHistoryEntity::class,
        SyncQueueEntity::class,
        UserSettingsEntity::class,
        AiGenerationHistoryEntity::class
    ],
    version = 3,
    exportSchema = false
)
@TypeConverters(Converters::class)
abstract class SeoStudioDatabase : RoomDatabase() {
    abstract fun articleDao(): ArticleDao
    abstract fun seoReportDao(): SeoReportDao
    abstract fun accountDao(): AccountDao
    abstract fun publishingDao(): PublishingDao
    abstract fun userSettingsDao(): UserSettingsDao
    abstract fun aiHistoryDao(): AiHistoryDao
}
