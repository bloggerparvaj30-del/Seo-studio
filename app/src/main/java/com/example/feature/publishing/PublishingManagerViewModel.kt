package com.example.feature.publishing

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.common.ConnectivityObserver
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.repository.AccountRepository
import com.example.data.repository.ArticleRepository
import com.example.domain.model.Article
import com.example.domain.model.BlogDestination
import com.example.domain.model.PlatformType
import com.example.domain.model.PublishResult
import com.example.domain.model.PublishTargetStatus
import com.example.domain.model.PublishingDestination
import com.example.domain.model.PublishingHistoryItem
import com.example.domain.model.PublishingStatus
import com.example.domain.model.RemoteCategory
import com.example.domain.publishing.PublishingSyncWorker
import com.example.domain.publishing.UnifiedPublishingManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class PublishingUiState(
    val article: Article? = null,
    val destinations: List<BlogDestination> = emptyList(),
    val selectedDestinationIds: Set<String> = emptySet(),
    val selectedWpCategoryIds: Map<String, Set<String>> = emptyMap(),
    val availableWpCategories: Map<String, List<RemoteCategory>> = emptyMap(),
    val tagsOrLabelsCsv: String = "",
    val targetStatus: PublishTargetStatus = PublishTargetStatus.DRAFT,
    val isOnline: Boolean = false,
    val isPublishing: Boolean = false,
    val results: List<PublishResult> = emptyList(),
    val history: List<PublishingHistoryItem> = emptyList(),
    val showConfirmDialog: Boolean = false,
    val statusBanner: String? = null
)

@HiltViewModel
class PublishingManagerViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    savedStateHandle: SavedStateHandle,
    articleRepository: ArticleRepository,
    private val accountRepository: AccountRepository,
    private val unifiedPublishingManager: UnifiedPublishingManager,
    connectivityObserver: ConnectivityObserver,
    preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    private val articleId: String = savedStateHandle.get<String>("articleId").orEmpty()

    private val selectedDestIds = MutableStateFlow<Set<String>>(emptySet())
    private val selectedCategoryMap = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    private val tagsOverrideFlow = MutableStateFlow<String?>(null)
    private val targetStatusFlow = MutableStateFlow(PublishTargetStatus.DRAFT)
    private val isPublishingFlow = MutableStateFlow(false)
    private val resultsFlow = MutableStateFlow<List<PublishResult>>(emptyList())
    private val confirmDialogFlow = MutableStateFlow(false)
    private val bannerFlow = MutableStateFlow<String?>(null)
    private val wpCategoriesMap = MutableStateFlow<Map<String, List<RemoteCategory>>>(emptyMap())

    init {
        viewModelScope.launch {
            val prefs = preferencesRepository.preferences.first()
            targetStatusFlow.value = prefs.defaultPublishStatus

            // Observe categories for WordPress destinations
            accountRepository.observeAllDestinations().collect { dests ->
                dests.filter { it.platform == PlatformType.WORDPRESS }.forEach { dest ->
                    launch {
                        accountRepository.observeCategories(dest.id).collect { cats ->
                            wpCategoriesMap.update { it + (dest.id to cats) }
                        }
                    }
                }
            }
        }
    }

    val uiState: StateFlow<PublishingUiState> = combine(
        articleRepository.observeArticle(articleId),
        accountRepository.observeAllDestinations(),
        accountRepository.observeAllPublishingHistory(),
        connectivityObserver.observe(),
        combine(
            selectedDestIds,
            selectedCategoryMap,
            tagsOverrideFlow,
            targetStatusFlow,
            combine(isPublishingFlow, resultsFlow, confirmDialogFlow, bannerFlow, wpCategoriesMap) { pub, res, dlg, ban, cats ->
                PubExtra(pub, res, dlg, ban, cats)
            }
        ) { selDests, selCats, tags, st, extra ->
            PubSelection(selDests, selCats, tags, st, extra)
        }
    ) { article, destinations, allHistory, online, sel ->
        val effectiveTags = sel.tags ?: article?.tags?.joinToString(", ").orEmpty()
        PublishingUiState(
            article = article,
            destinations = destinations,
            selectedDestinationIds = sel.selDests,
            selectedWpCategoryIds = sel.selCats,
            availableWpCategories = sel.extra.cats,
            tagsOrLabelsCsv = effectiveTags,
            targetStatus = sel.st,
            isOnline = online,
            isPublishing = sel.extra.isPublishing,
            results = sel.extra.results,
            history = allHistory.filter { it.articleId == articleId },
            showConfirmDialog = sel.extra.confirmDialog,
            statusBanner = sel.extra.banner
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PublishingUiState())

    fun toggleDestination(destinationId: String) {
        selectedDestIds.update { cur ->
            if (destinationId in cur) cur - destinationId else cur + destinationId
        }
    }

    fun toggleWpCategory(destinationId: String, remoteCategoryId: String) {
        selectedCategoryMap.update { cur ->
            val existing = cur[destinationId].orEmpty()
            val updated = if (remoteCategoryId in existing) existing - remoteCategoryId else existing + remoteCategoryId
            cur + (destinationId to updated)
        }
    }

    fun updateTagsCsv(csv: String) {
        tagsOverrideFlow.value = csv
    }

    fun setTargetStatus(status: PublishTargetStatus) {
        targetStatusFlow.value = status
    }

    fun requestPublishConfirmation() {
        if (uiState.value.selectedDestinationIds.isEmpty()) {
            bannerFlow.value = "Select at least one Blogger blog or WordPress site."
            return
        }
        confirmDialogFlow.value = true
    }

    fun dismissConfirmation() {
        confirmDialogFlow.value = false
    }

    fun executePublish() {
        confirmDialogFlow.value = false
        val state = uiState.value
        val article = state.article ?: return
        val chosen = buildSelectedDestinations(state)
        if (chosen.isEmpty()) return

        if (!state.isOnline) {
            // Queue explicitly approved background sync when offline
            viewModelScope.launch {
                unifiedPublishingManager.queueForBackgroundSync(
                    article = article,
                    destinations = chosen,
                    targetStatus = state.targetStatus,
                    userApproved = true
                )
                PublishingSyncWorker.enqueue(context)
                bannerFlow.value = "Offline: queued ${chosen.size} destination(s) for background sync when internet returns."
            }
            return
        }

        viewModelScope.launch {
            isPublishingFlow.value = true
            bannerFlow.value = null
            val batch = unifiedPublishingManager.publishToDestinations(
                article = article,
                destinations = chosen,
                targetStatus = state.targetStatus
            )
            resultsFlow.value = batch.results
            isPublishingFlow.value = false
            bannerFlow.value = when {
                batch.allSucceeded -> "Published to all ${batch.results.size} destination(s) successfully."
                batch.hasPartialSuccess -> "Partial success: succeeded posts are preserved. Retry only the failed destination(s)."
                else -> "Publishing failed. Inspect error details and retry."
            }
        }
    }

    fun retryFailedOnly() {
        val state = uiState.value
        val article = state.article ?: return
        val failedIds = state.results.filter { it.status == PublishingStatus.FAILED }.map { it.destinationId }.toSet()
        if (failedIds.isEmpty()) return
        val failedDests = buildSelectedDestinations(state).filter { it.destinationId in failedIds }

        viewModelScope.launch {
            isPublishingFlow.value = true
            val retryBatch = unifiedPublishingManager.retryFailedDestinations(
                article = article,
                failedDestinations = failedDests,
                targetStatus = state.targetStatus
            )
            // Merge new retry results with existing succeeded results
            val merged = state.results.map { prev ->
                retryBatch.results.firstOrNull { it.destinationId == prev.destinationId } ?: prev
            }
            resultsFlow.value = merged
            isPublishingFlow.value = false
            bannerFlow.value = if (merged.all { it.status == PublishingStatus.SUCCEEDED }) {
                "Retry succeeded! No duplicate posts created."
            } else {
                "Some destination(s) still failed."
            }
        }
    }

    private fun buildSelectedDestinations(state: PublishingUiState): List<PublishingDestination> {
        val tags = state.tagsOrLabelsCsv.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        return state.destinations
            .filter { it.id in state.selectedDestinationIds }
            .map { dest ->
                val priorPostId = state.history
                    .firstOrNull { it.destinationId == dest.id && it.status == PublishingStatus.SUCCEEDED }
                    ?.remotePostId
                PublishingDestination(
                    destinationId = dest.id,
                    accountId = dest.accountId,
                    platform = dest.platform,
                    remoteBlogId = dest.remoteBlogId,
                    blogName = dest.blogName,
                    blogUrl = dest.blogUrl,
                    selectedCategoryIds = state.selectedWpCategoryIds[dest.id].orEmpty().toList(),
                    selectedTagNames = tags,
                    existingRemotePostId = priorPostId
                )
            }
    }
}

private data class PubExtra(
    val isPublishing: Boolean,
    val results: List<PublishResult>,
    val confirmDialog: Boolean,
    val banner: String?,
    val cats: Map<String, List<RemoteCategory>>
)

private data class PubSelection(
    val selDests: Set<String>,
    val selCats: Map<String, Set<String>>,
    val tags: String?,
    val st: PublishTargetStatus,
    val extra: PubExtra
)
