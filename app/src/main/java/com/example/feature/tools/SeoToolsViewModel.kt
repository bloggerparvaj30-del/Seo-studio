package com.example.feature.tools

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.ConnectivityObserver
import com.example.data.remote.audit.LiveSiteInspector
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.example.domain.model.ImageSeoReport
import com.example.domain.model.KeywordAnalysisReport
import com.example.domain.model.LiveAuditResult
import com.example.domain.model.TechnicalSeoReport
import com.example.domain.tools.ImageSeoAnalyzer
import com.example.domain.tools.KeywordToolsEngine
import com.example.domain.tools.SchemaTemplateType
import com.example.domain.tools.TechnicalSeoEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SeoToolsUiState(
    val articles: List<Article> = emptyList(),
    val selectedArticle: Article? = null,
    val keywordReport: KeywordAnalysisReport? = null,
    val imageReport: ImageSeoReport? = null,
    val technicalReport: TechnicalSeoReport? = null,
    val selectedSchemaType: SchemaTemplateType? = null,
    val generatedSchema: String = "",
    val jsonLdValidationInput: String = "",
    val jsonLdValidationResult: String? = null,
    val isOnline: Boolean = false,
    val auditUrlInput: String = "",
    val isAuditingLive: Boolean = false,
    val liveAuditResult: LiveAuditResult? = null,
    val liveAuditError: String? = null
)

@HiltViewModel
class SeoToolsViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    articleRepository: ArticleRepository,
    private val keywordToolsEngine: KeywordToolsEngine,
    private val imageSeoAnalyzer: ImageSeoAnalyzer,
    private val technicalSeoEngine: TechnicalSeoEngine,
    private val liveSiteInspector: LiveSiteInspector,
    connectivityObserver: ConnectivityObserver
) : ViewModel() {

    private val initialArticleId: String? = savedStateHandle.get<String>("articleId")
    private val selectedArticleIdFlow = MutableStateFlow(initialArticleId)
    private val selectedSchemaTypeFlow = MutableStateFlow<SchemaTemplateType?>(null)
    private val generatedSchemaFlow = MutableStateFlow("")
    private val jsonLdInputFlow = MutableStateFlow("")
    private val jsonLdValidationFlow = MutableStateFlow<String?>(null)
    private val auditUrlFlow = MutableStateFlow("")
    private val isAuditingFlow = MutableStateFlow(false)
    private val liveAuditResultFlow = MutableStateFlow<LiveAuditResult?>(null)
    private val liveAuditErrorFlow = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SeoToolsUiState> = combine(
        articleRepository.observeAllArticles(),
        selectedArticleIdFlow,
        connectivityObserver.observe(),
        combine(selectedSchemaTypeFlow, generatedSchemaFlow) { schemaType, schema -> schemaType to schema },
        combine(
            jsonLdInputFlow,
            jsonLdValidationFlow,
            auditUrlFlow,
            isAuditingFlow,
            combine(liveAuditResultFlow, liveAuditErrorFlow) { res, err -> res to err }
        ) { jIn, jVal, url, loading, resPair ->
            Tuple5(jIn, jVal, url, loading, resPair)
        }
    ) { articles, chosenId, online, schemaPair, extra ->
        val active = articles.firstOrNull { it.id == chosenId } ?: articles.firstOrNull()
        val kwReport = active?.let { keywordToolsEngine.analyzeKeywords(it) }
        val imgReport = active?.let { imageSeoAnalyzer.analyzeArticleImages(it) }
        val techReport = active?.let { technicalSeoEngine.analyzeOffline(it) }
        SeoToolsUiState(
            articles = articles,
            selectedArticle = active,
            keywordReport = kwReport,
            imageReport = imgReport,
            technicalReport = techReport,
            selectedSchemaType = schemaPair.first,
            generatedSchema = schemaPair.second,
            jsonLdValidationInput = extra.a,
            jsonLdValidationResult = extra.b,
            isOnline = online,
            auditUrlInput = extra.c,
            isAuditingLive = extra.d,
            liveAuditResult = extra.e.first,
            liveAuditError = extra.e.second
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SeoToolsUiState()
    )

    fun selectArticle(articleId: String) {
        selectedArticleIdFlow.value = articleId
    }

    fun generateSchema(type: SchemaTemplateType) {
        selectedSchemaTypeFlow.value = type
        val article = uiState.value.selectedArticle ?: return
        val schema = technicalSeoEngine.generateSchemaMarkup(type, article)
        generatedSchemaFlow.value = schema
        val innerJson = schema.substringAfter(">").substringBeforeLast("<").trim()
        jsonLdInputFlow.value = innerJson
        jsonLdValidationFlow.value = technicalSeoEngine.validateJsonLd(innerJson) ?: "Valid JSON-LD schema."
    }

    fun updateJsonLdInput(raw: String) {
        jsonLdInputFlow.value = raw
    }

    fun validateJsonLdInput() {
        val err = technicalSeoEngine.validateJsonLd(jsonLdInputFlow.value)
        jsonLdValidationFlow.value = err ?: "Valid JSON-LD syntax with @context and @type."
    }

    fun updateAuditUrl(url: String) {
        auditUrlFlow.value = url
    }

    fun runLiveWebsiteAudit() {
        val target = auditUrlFlow.value.trim()
        if (target.isEmpty()) {
            liveAuditErrorFlow.value = "Enter a website URL to inspect."
            return
        }
        viewModelScope.launch {
            isAuditingFlow.value = true
            liveAuditErrorFlow.value = null
            val res = liveSiteInspector.inspectWebsite(target)
            res.onSuccess {
                liveAuditResultFlow.value = it
            }.onFailure { err ->
                liveAuditErrorFlow.value = err.message ?: "Live audit failed."
            }
            isAuditingFlow.value = false
        }
    }
}

private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)
