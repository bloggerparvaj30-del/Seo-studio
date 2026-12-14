package com.example.core.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object DatabaseMigrations {
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `article_revisions` (
                    `id` TEXT NOT NULL,
                    `articleId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `htmlContent` TEXT NOT NULL,
                    `seoScore` INTEGER NOT NULL,
                    `summaryNote` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`articleId`) REFERENCES `articles`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_article_revisions_articleId_createdAt` ON `article_revisions` (`articleId`, `createdAt`)"
            )
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `ai_generation_history` (
                    `id` TEXT NOT NULL,
                    `articleId` TEXT,
                    `topic` TEXT NOT NULL,
                    `focusKeyword` TEXT NOT NULL,
                    `secondaryKeywordsJson` TEXT NOT NULL,
                    `language` TEXT NOT NULL,
                    `targetWordCount` INTEGER NOT NULL,
                    `tone` TEXT NOT NULL,
                    `audience` TEXT NOT NULL,
                    `writingStyle` TEXT NOT NULL,
                    `providerMode` TEXT NOT NULL,
                    `modelId` TEXT NOT NULL,
                    `generatedTitle` TEXT NOT NULL,
                    `generatedSeoTitle` TEXT NOT NULL,
                    `generatedMetaDescription` TEXT NOT NULL,
                    `generatedSlug` TEXT NOT NULL,
                    `generatedHtml` TEXT NOT NULL,
                    `promptSummary` TEXT NOT NULL,
                    `seoScore` INTEGER NOT NULL,
                    `wordCount` INTEGER NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent()
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_generation_history_createdAt` ON `ai_generation_history` (`createdAt`)"
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_ai_generation_history_articleId` ON `ai_generation_history` (`articleId`)"
            )
        }
    }
}
