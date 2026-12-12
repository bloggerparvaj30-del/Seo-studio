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
}
