package com.example.core.database.converter

import androidx.room.TypeConverter
import com.example.domain.model.ArticleStatus
import com.example.domain.model.CheckStatus
import com.example.domain.model.ContentLanguage
import com.example.domain.model.EditorMode
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishErrorType
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingStatus
import com.example.domain.model.SeoCategory

class Converters {
    @TypeConverter fun fromArticleStatus(value: ArticleStatus): String = value.name
    @TypeConverter fun toArticleStatus(value: String): ArticleStatus =
        runCatching { ArticleStatus.valueOf(value) }.getOrDefault(ArticleStatus.DRAFT)

    @TypeConverter fun fromEditorMode(value: EditorMode): String = value.name
    @TypeConverter fun toEditorMode(value: String): EditorMode =
        runCatching { EditorMode.valueOf(value) }.getOrDefault(EditorMode.RICH_TEXT)

    @TypeConverter fun fromContentLanguage(value: ContentLanguage): String = value.name
    @TypeConverter fun toContentLanguage(value: String): ContentLanguage =
        runCatching { ContentLanguage.valueOf(value) }.getOrDefault(ContentLanguage.ENGLISH)

    @TypeConverter fun fromCheckStatus(value: CheckStatus): String = value.name
    @TypeConverter fun toCheckStatus(value: String): CheckStatus =
        runCatching { CheckStatus.valueOf(value) }.getOrDefault(CheckStatus.INFO)

    @TypeConverter fun fromSeoCategory(value: SeoCategory): String = value.name
    @TypeConverter fun toSeoCategory(value: String): SeoCategory =
        runCatching { SeoCategory.valueOf(value) }.getOrDefault(SeoCategory.CONTENT_STRUCTURE)

    @TypeConverter fun fromPlatformType(value: PlatformType): String = value.name
    @TypeConverter fun toPlatformType(value: String): PlatformType =
        runCatching { PlatformType.valueOf(value) }.getOrDefault(PlatformType.BLOGGER)

    @TypeConverter fun fromPublishTargetStatus(value: PublishTargetStatus): String = value.name
    @TypeConverter fun toPublishTargetStatus(value: String): PublishTargetStatus =
        runCatching { PublishTargetStatus.valueOf(value) }.getOrDefault(PublishTargetStatus.DRAFT)

    @TypeConverter fun fromPublishingStatus(value: PublishingStatus): String = value.name
    @TypeConverter fun toPublishingStatus(value: String): PublishingStatus =
        runCatching { PublishingStatus.valueOf(value) }.getOrDefault(PublishingStatus.PENDING)

    @TypeConverter fun fromPublishErrorType(value: PublishErrorType): String = value.name
    @TypeConverter fun toPublishErrorType(value: String): PublishErrorType =
        runCatching { PublishErrorType.valueOf(value) }.getOrDefault(PublishErrorType.NONE)
}
