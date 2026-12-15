package com.example

import android.content.Context
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.database.SeoStudioDatabase
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.remote.ai.AiApiService
import com.example.data.remote.ai.AiRemoteDataSource
import com.example.data.remote.ai.DefaultFirebaseIdTokenProvider
import com.example.data.remote.ai.FirebaseIdTokenProvider
import com.example.data.repository.ArticleRepository
import com.example.domain.ai.AiArticleGenerator
import com.example.domain.ai.AiArticleRequest
import com.example.domain.ai.AiAssistRequest
import com.example.domain.ai.AiAssistantAction
import com.example.domain.ai.AiDestinationConsent
import com.example.domain.ai.AiGenerationAction
import com.example.domain.ai.AiLanguage
import com.example.domain.ai.AiModelCatalog
import com.example.domain.ai.AiProviderConfig
import com.example.domain.ai.AiProviderException
import com.example.domain.ai.AiResultValidator
import com.example.domain.ai.AiTone
import com.example.domain.ai.AiWritingAssistant
import com.example.domain.ai.AiWritingStyle
import com.example.domain.ai.ArticlePromptBuilder
import com.example.domain.ai.BackendProxyAiProvider
import com.example.domain.ai.FirebaseAiProvider
import com.example.domain.ai.WordCountCompletionStatus
import com.example.domain.ai.WordCountEvaluator
import com.example.domain.editor.BlockType
import com.example.domain.editor.InlineStyleSpan
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import com.example.domain.tools.ImageSeoAnalyzer
import com.example.feature.editor.EditorViewModel
import com.google.firebase.ai.type.ThinkingLevel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiWriterAndProviderTest {

    private lateinit var context: Context
    private lateinit var db: SeoStudioDatabase
    private lateinit var mockServer: MockWebServer
    private lateinit var moshi: Moshi
    private lateinit var textProcessor: MultilingualTextProcessor
    private lateinit var promptBuilder: ArticlePromptBuilder
    private lateinit var resultValidator: AiResultValidator
    private lateinit var aiRemoteDataSource: AiRemoteDataSource
    private lateinit var backendProvider: BackendProxyAiProvider
    private lateinit var firebaseProvider: FirebaseAiProvider
    private lateinit var preferencesRepository: UserPreferencesRepository
    private lateinit var articleRepository: ArticleRepository
    private lateinit var seoAnalyzerEngine: SeoAnalyzerEngine
    private lateinit var fakeTokenProvider: FakeFirebaseIdTokenProvider

    private val testDispatcher = StandardTestDispatcher()

    private class FakeFirebaseIdTokenProvider : FirebaseIdTokenProvider {
        var failWithAuthError: Boolean = false
        var calls: MutableList<Boolean> = mutableListOf()
        override suspend fun requireBearerToken(forceRefresh: Boolean): String {
            calls.add(forceRefresh)
            if (failWithAuthError) {
                throw AiProviderException.AuthenticationError("Sign-in required for backend proxy")
            }
            return if (forceRefresh) "refreshed-id-token" else "initial-id-token"
        }
    }

    private fun consentedConfig(
        mode: AiProviderMode,
        endpointUrl: String = "",
        modelId: String = AiModelCatalog.defaultModelFor(mode)
    ): AiProviderConfig = AiProviderConfig(
        mode = mode,
        backendEndpointUrl = endpointUrl,
        modelId = modelId,
        consentGranted = true,
        consentedDestinationKey = AiDestinationConsent.signatureFor(mode, endpointUrl)
    )

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SeoStudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        mockServer = MockWebServer()
        mockServer.start()

        moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val client = OkHttpClient.Builder()
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(3, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val req = chain.request()
                val mockUrl = mockServer.url("/")
                val rewritten = req.url.newBuilder()
                    .scheme(mockUrl.scheme)
                    .host(mockUrl.host)
                    .port(mockUrl.port)
                    .build()
                chain.proceed(req.newBuilder().url(rewritten).build())
            }
            .build()

        val retrofit = Retrofit.Builder()
            .baseUrl(mockServer.url("/"))
            .client(client)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()

        val apiService = retrofit.create(AiApiService::class.java)
        fakeTokenProvider = FakeFirebaseIdTokenProvider()
        textProcessor = MultilingualTextProcessor()
        seoAnalyzerEngine = SeoAnalyzerEngine(textProcessor)
        promptBuilder = ArticlePromptBuilder()
        resultValidator = AiResultValidator(textProcessor)
        aiRemoteDataSource = AiRemoteDataSource(apiService, moshi, fakeTokenProvider)
        backendProvider = BackendProxyAiProvider(aiRemoteDataSource, promptBuilder, resultValidator)
        firebaseProvider = FirebaseAiProvider(context, promptBuilder, resultValidator)
        preferencesRepository = UserPreferencesRepository(context)
        articleRepository = ArticleRepository(
            articleDao = db.articleDao(),
            seoReportDao = db.seoReportDao(),
            textProcessor = textProcessor,
            seoAnalyzerEngine = seoAnalyzerEngine,
            imageSeoAnalyzer = ImageSeoAnalyzer(context)
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        mockServer.shutdown()
        db.close()
    }

    @Test
    fun `model catalog rejects deprecated or unsupported models without silent substitution`() {
        assertEquals("gemini-4-hydrogen", AiModelCatalog.validateModel(AiProviderMode.FIREBASE_GEMINI, "gemini-4-hydrogen"))
        assertEquals("gemini-3.5-flash-lite", AiModelCatalog.validateModel(AiProviderMode.FIREBASE_GEMINI, "gemini-3.5-flash-lite"))
        assertEquals(ThinkingLevel.MINIMAL, AiModelCatalog.thinkingLevelForFirebaseModel("gemini-3.5-flash-lite"))
        assertEquals(ThinkingLevel.LOW, AiModelCatalog.thinkingLevelForFirebaseModel("gemini-4-hydrogen"))
        assertEquals("gpt-4o-mini", AiModelCatalog.validateModel(AiProviderMode.BACKEND_OPENAI, "gpt-4o-mini"))

        var invalidFirebaseThrew = false
        try {
            AiModelCatalog.validateModel(AiProviderMode.FIREBASE_GEMINI, "gemini-1.5-pro")
        } catch (_: AiProviderException.InvalidModel) {
            invalidFirebaseThrew = true
        }
        assertTrue(invalidFirebaseThrew)

        var invalidOpenAiThrew = false
        try {
            AiModelCatalog.validateModel(AiProviderMode.BACKEND_OPENAI, "gpt-3.5-legacy")
        } catch (_: AiProviderException.InvalidModel) {
            invalidOpenAiThrew = true
        }
        assertTrue(invalidOpenAiThrew)
    }

    @Test
    fun `prompt builder formats Bengali and English briefs and preserves tail context on long article continuation`() {
        val bnPrompt = promptBuilder.buildStructuredArticlePrompt(
            AiArticleRequest(
                topic = "বাংলায় এসইও করার নিয়ম",
                primaryKeyword = "বাংলায় এসইও",
                secondaryKeywords = listOf("কীওয়ার্ড রিসার্চ", "অন-পেজ এসইও"),
                language = AiLanguage.BENGALI,
                targetWordCount = 2500,
                tone = AiTone.INFORMATIVE,
                writingStyle = AiWritingStyle.HOW_TO
            )
        )
        assertTrue(bnPrompt.contains("Bengali (বাংলা)"))
        assertTrue(bnPrompt.contains("2500 words"))
        assertTrue(bnPrompt.contains("বাংলায় এসইও"))
        assertTrue(promptBuilder.buildArticleSystemInstruction(AiLanguage.BENGALI).contains("প্রমিত বাংলা"))

        // Long article (> 8500 chars) continuation must include the end-of-article marker, NOT truncate to first 5000 chars!
        val fillerBody = "<h2>Early Section</h2>" + "<p>Introductory paragraph filler text. </p>".repeat(260)
        val longHtml = "$fillerBody<h2>Final Existing Heading</h2><p>UNIQUE_TAIL_CONTEXT_ANCHOR paragraph right before continuation.</p>"
        val continuePrompt = promptBuilder.buildSectionActionPrompt(
            AiArticleRequest(
                topic = "Technical SEO",
                primaryKeyword = "Technical SEO",
                existingTitle = "Technical SEO Guide",
                existingHtml = longHtml,
                action = AiGenerationAction.CONTINUE_WRITING
            )
        )
        assertTrue(continuePrompt.contains("UNIQUE_TAIL_CONTEXT_ANCHOR"))
        assertTrue(continuePrompt.contains("Final Existing Heading"))

        val expandPrompt = promptBuilder.buildStructuredArticlePrompt(
            AiArticleRequest(
                topic = "Technical SEO",
                primaryKeyword = "Technical SEO",
                existingTitle = "Technical SEO Guide",
                existingHtml = "<h2>Core Web Vitals</h2><p>Short initial draft.</p>",
                targetWordCount = 2500,
                action = AiGenerationAction.EXPAND_ARTICLE
            )
        )
        assertTrue(expandPrompt.contains("Expand and enrich the following English article so it reaches approximately 2500 words"))
    }

    @Test
    fun `result validator parses structured JSON, sanitizes unsafe tags, and rejects empty payload`() {
        val raw = """
            {
              "title": "Android App SEO Guide",
              "seoTitle": "Android App SEO Guide 2026",
              "metaDescription": "Complete guide to optimizing Android blog editors and SEO workflows cleanly.",
              "slug": "android-app-seo-guide",
              "secondaryKeywords": ["kotlin seo", "blogger android"],
              "htmlContent": "<h2>Overview</h2><p>Clean content with <strong>bold</strong> text.</p><script>alert(1)</script>"
            }
        """.trimIndent()

        val parsed = resultValidator.parseAndValidateStructuredArticle(
            rawJsonOrText = raw,
            fallbackTopic = "Android SEO",
            fallbackKeyword = "SEO",
            modelUsed = "gemini-4-hydrogen",
            requestedWordCount = 1500
        )
        assertEquals("Android App SEO Guide", parsed.title)
        assertEquals("android-app-seo-guide", parsed.slug)
        assertEquals(1500, parsed.requestedWordCount)
        assertFalse(parsed.htmlContent.contains("<script>"))
        assertTrue(parsed.htmlContent.contains("<h2>Overview</h2>"))

        var threwInvalid = false
        try {
            resultValidator.parseAndValidateStructuredArticle("{not json", "Topic", "kw", "m")
        } catch (_: AiProviderException.InvalidResponse) {
            threwInvalid = true
        }
        assertTrue(threwInvalid)
    }

    @Test
    fun `destination-aware consent invalidates on provider or endpoint change and supports revocation`() = runTest {
        preferencesRepository.setAiProviderMode(AiProviderMode.FIREBASE_GEMINI)
        preferencesRepository.grantAiConsentForCurrentDestination()
        assertTrue(preferencesRepository.preferences.first().hasValidAiConsentForActiveDestination)

        // Switching provider invalidates consent automatically
        preferencesRepository.setAiProviderMode(AiProviderMode.BACKEND_OPENAI)
        preferencesRepository.setAiBackendEndpointUrl("https://proxy-a.example.com/v1/generate")
        assertFalse(preferencesRepository.preferences.first().hasValidAiConsentForActiveDestination)

        // Grant for proxy-a
        preferencesRepository.grantAiConsentForCurrentDestination()
        assertTrue(preferencesRepository.preferences.first().hasValidAiConsentForActiveDestination)

        // Changing backend host invalidates consent
        preferencesRepository.setAiBackendEndpointUrl("https://proxy-b.example.com/v1/generate")
        assertFalse(preferencesRepository.preferences.first().hasValidAiConsentForActiveDestination)

        // Re-grant then explicitly revoke
        preferencesRepository.grantAiConsentForCurrentDestination()
        assertTrue(preferencesRepository.preferences.first().hasValidAiConsentForActiveDestination)
        preferencesRepository.revokeAiConsent()
        assertFalse(preferencesRepository.preferences.first().hasValidAiConsentForActiveDestination)
    }

    @Test
    fun `generator enforces consent, destination mismatch, and validates unconfigured backend endpoint`() = runTest {
        val generator = AiArticleGenerator(
            firebaseAiProvider = firebaseProvider,
            backendProxyAiProvider = backendProvider,
            promptBuilder = promptBuilder,
            resultValidator = resultValidator,
            seoAnalyzerEngine = seoAnalyzerEngine,
            preferencesRepository = preferencesRepository,
            aiHistoryDao = db.aiHistoryDao()
        )

        var consentThrew = false
        try {
            generator.generateFullArticle(
                request = AiArticleRequest(topic = "Test Topic", primaryKeyword = "Test"),
                overrideConfig = AiProviderConfig(consentGranted = false)
            )
        } catch (_: AiProviderException.ConsentRequired) {
            consentThrew = true
        }
        assertTrue(consentThrew)

        // Mismatched destination consent also fails with ConsentRequired
        var mismatchThrew = false
        try {
            generator.generateFullArticle(
                request = AiArticleRequest(topic = "Test Topic", primaryKeyword = "Test"),
                overrideConfig = AiProviderConfig(
                    mode = AiProviderMode.BACKEND_OPENAI,
                    backendEndpointUrl = "https://proxy-b.example.com/v1/generate",
                    consentGranted = true,
                    consentedDestinationKey = AiDestinationConsent.signatureFor(
                        AiProviderMode.BACKEND_OPENAI,
                        "https://proxy-a.example.com/v1/generate"
                    )
                )
            )
        } catch (_: AiProviderException.ConsentRequired) {
            mismatchThrew = true
        }
        assertTrue(mismatchThrew)

        var endpointThrew = false
        try {
            generator.generateFullArticle(
                request = AiArticleRequest(topic = "Test Topic", primaryKeyword = "Test"),
                overrideConfig = consentedConfig(AiProviderMode.BACKEND_OPENAI, endpointUrl = "")
            )
        } catch (_: AiProviderException.UnconfiguredEndpoint) {
            endpointThrew = true
        }
        assertTrue(endpointThrew)
    }

    @Test
    fun `real id token provider fails loudly when unauthenticated and remote data source retries 401 and parses SSE stream`() = runTest {
        // DefaultFirebaseIdTokenProvider in test environment has no signed-in user -> must throw AuthenticationError
        val defaultProvider = DefaultFirebaseIdTokenProvider(context)
        var unauthenticatedThrew = false
        try {
            defaultProvider.requireBearerToken(false)
        } catch (_: AiProviderException.AuthenticationError) {
            unauthenticatedThrew = true
        }
        assertTrue(unauthenticatedThrew)

        // Fake token provider returning auth failure aborts request before network call
        fakeTokenProvider.failWithAuthError = true
        var remoteAuthThrew = false
        try {
            backendProvider.generateText(
                task = "rewrite",
                languageCode = "en",
                prompt = "Hello",
                systemInstruction = "Sys",
                config = consentedConfig(AiProviderMode.BACKEND_OPENAI, "https://proxy.example.com/v1/generate")
            )
        } catch (_: AiProviderException.AuthenticationError) {
            remoteAuthThrew = true
        }
        assertTrue(remoteAuthThrew)
        assertEquals(0, mockServer.requestCount)
        fakeTokenProvider.failWithAuthError = false

        // 401 retry with forceRefresh = true followed by genuine incremental SSE text/event-stream response
        fakeTokenProvider.calls.clear()
        mockServer.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":"expired"}"""))
        val sseBody = buildString {
            appendLine("""event: delta""")
            appendLine("""data: {"type":"delta","delta":"First chunk "}""")
            appendLine()
            appendLine("""event: delta""")
            appendLine("""data: {"text":"and second chunk."}""")
            appendLine()
            appendLine("""event: done""")
            appendLine("""data: {"type":"done","text":"First chunk and second chunk.","modelUsed":"gpt-4o-mini"}""")
            appendLine()
        }
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setHeader("Content-Type", "text/event-stream")
                .setBody(sseBody)
        )

        val streamedChunks = mutableListOf<String>()
        val finalResult = backendProvider.generateText(
            task = "improve",
            languageCode = "en",
            prompt = "Test SSE",
            systemInstruction = "Help",
            config = consentedConfig(AiProviderMode.BACKEND_OPENAI, "https://proxy.example.com/v1/generate"),
            onStreamProgress = { streamedChunks.add(it) }
        )

        assertEquals("First chunk and second chunk.", finalResult)
        assertEquals(listOf(false, true), fakeTokenProvider.calls)
        assertTrue(streamedChunks.any { it == "First chunk " })
        assertTrue(streamedChunks.last() == "First chunk and second chunk.")
    }

    @Test
    fun `backend proxy generates article, evaluates SEO score, validates word count, and handles HTTP 429`() = runTest {
        mockServer.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "title": "Technical SEO Checklist",
                  "seoTitle": "Technical SEO Checklist 2026",
                  "metaDescription": "Essential technical SEO checklist covering speed, structured data, and mobile UX.",
                  "slug": "technical-seo-checklist",
                  "secondaryKeywords": ["core web vitals", "schema markup"],
                  "htmlContent": "<h2>Core Web Vitals</h2><p>Technical SEO improves crawlability and speed.</p><ul><li>Fast LCP</li></ul>",
                  "modelUsed": "gpt-4o-mini"
                }
                """.trimIndent()
            )
        )

        val generator = AiArticleGenerator(
            firebaseAiProvider = firebaseProvider,
            backendProxyAiProvider = backendProvider,
            promptBuilder = promptBuilder,
            resultValidator = resultValidator,
            seoAnalyzerEngine = seoAnalyzerEngine,
            preferencesRepository = preferencesRepository,
            aiHistoryDao = db.aiHistoryDao()
        )

        val generated = generator.generateFullArticle(
            request = AiArticleRequest(topic = "Technical SEO", primaryKeyword = "Technical SEO", targetWordCount = 1500),
            overrideConfig = consentedConfig(
                mode = AiProviderMode.BACKEND_OPENAI,
                endpointUrl = "https://proxy.example.com/v1/generate",
                modelId = "gpt-4o-mini"
            )
        )
        assertNotNull(generated.seoReport)
        assertTrue((generated.seoReport?.totalScore ?: 0) > 0)
        assertEquals("gpt-4o-mini", generated.modelUsed)
        assertEquals(1500, generated.requestedWordCount)

        val wcValidation = WordCountEvaluator.evaluate(1500, generated.seoReport?.textMetrics?.wordCount ?: 0)
        assertEquals(WordCountCompletionStatus.TOO_SHORT, wcValidation.status)
        assertTrue(wcValidation.canOfferExpand)

        assertEquals(
            WordCountCompletionStatus.MATCHED,
            WordCountEvaluator.evaluate(1000, 960).status
        )

        // Rate limit 429 test
        mockServer.enqueue(
            MockResponse().setResponseCode(429).setBody("""{"error":"rate_limit","message":"Too many requests"}""")
        )
        var rateLimited = false
        try {
            generator.generateFullArticle(
                request = AiArticleRequest(topic = "Technical SEO", primaryKeyword = "Technical SEO"),
                overrideConfig = consentedConfig(
                    mode = AiProviderMode.BACKEND_OPENAI,
                    endpointUrl = "https://proxy.example.com/v1/generate"
                )
            )
        } catch (_: AiProviderException.RateLimited) {
            rateLimited = true
        }
        assertTrue(rateLimited)
    }

    @Test
    fun `coroutine cancellation aborts slow backend request cleanly`() = runTest {
        mockServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBodyDelay(2, TimeUnit.SECONDS)
                .setBody("""{"text":"Done"}""")
        )
        val job = async {
            backendProvider.generateText(
                task = "rewrite",
                languageCode = "en",
                prompt = "Rewrite this",
                systemInstruction = "Help",
                config = consentedConfig(
                    mode = AiProviderMode.BACKEND_GEMINI,
                    endpointUrl = "https://proxy.example.com/v1/generate"
                )
            )
        }
        delay(50)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }

    @Test
    fun `editor viewmodel preserves inline spans on list enter split and guards stale ai selection`() = runTest(testDispatcher) {
        preferencesRepository.setAiProviderMode(AiProviderMode.BACKEND_OPENAI)
        preferencesRepository.setAiBackendEndpointUrl("https://proxy.example.com/v1/generate")
        preferencesRepository.grantAiConsentForCurrentDestination()

        val assistant = AiWritingAssistant(
            firebaseAiProvider = firebaseProvider,
            backendProxyAiProvider = backendProvider,
            promptBuilder = promptBuilder,
            resultValidator = resultValidator,
            textProcessor = textProcessor,
            preferencesRepository = preferencesRepository
        )

        val viewModel = EditorViewModel(
            savedStateHandle = SavedStateHandle(),
            articleRepository = articleRepository,
            seoAnalyzerEngine = seoAnalyzerEngine,
            textProcessor = textProcessor,
            preferencesRepository = preferencesRepository,
            aiWritingAssistant = assistant
        )
        var initTicks = 0
        while (initTicks < 100 && (viewModel.uiState.value.isLoading || viewModel.uiState.value.focusedBlockId.isBlank())) {
            advanceUntilIdle()
            Thread.sleep(20)
            initTicks++
        }

        val blockId = viewModel.uiState.value.focusedBlockId
        viewModel.updateBlockText(blockId, "Write great বাংলা SEO copy today.", TextRange(12, 17))
        // Bold strictly "বাংলা" [12, 17)
        viewModel.toggleFocusedStyle(bold = true)

        val htmlAfterBold = viewModel.uiState.value.htmlSource
        assertTrue(htmlAfterBold.contains("<strong>বাংলা</strong>"))
        assertFalse(htmlAfterBold.contains("<strong>Write"))

        // Rich Find & Replace preserves surrounding spans
        viewModel.replaceInEditor("today", "now", replaceAll = true)
        assertTrue(viewModel.uiState.value.htmlSource.contains("<strong>বাংলা</strong> SEO copy now."))

        // Undo restores "today" and refreshes restored block ID
        viewModel.undo()
        assertTrue(viewModel.uiState.value.htmlSource.contains("today."))
        val postUndoBlockId = viewModel.uiState.value.focusedBlockId

        // Ordered/Unordered list Enter split preserves tail bold spans and listNestLevel
        viewModel.changeFocusedBlockType(BlockType.ORDERED_LIST_ITEM)
        viewModel.adjustFocusedListIndent(+1)
        val boldBlock = viewModel.uiState.value.richBlocks.first { it.id == postUndoBlockId }
        val boldedText = boldBlock.text
        // Split right before "great" so "বাংলা" [12,17) lands in the second list item!
        val nlInsertPos = boldedText.indexOf("great")
        val splitInput = boldedText.substring(0, nlInsertPos) + "\n" + boldedText.substring(nlInsertPos)
        viewModel.updateBlockText(postUndoBlockId, splitInput)
        val afterListSplit = viewModel.uiState.value.richBlocks
        assertEquals(2, afterListSplit.size)
        assertEquals(BlockType.ORDERED_LIST_ITEM, afterListSplit[1].type)
        assertEquals(1, afterListSplit[1].listNestLevel)
        assertTrue(afterListSplit[1].inlineSpans.any { it.bold && afterListSplit[1].text.substring(it.start, it.end) == "বাংলা" })

        // Undo back to single block for AI Assistant tests
        viewModel.undo()
        val assistBlockId = viewModel.uiState.value.focusedBlockId
        viewModel.changeFocusedBlockType(BlockType.PARAGRAPH)

        // AI Assistant preview-before-apply + stale selection guard
        mockServer.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"text":"ভালো বাংলা"}""")
        )
        val currentText = viewModel.uiState.value.richBlocks.first { it.id == assistBlockId }.text
        val targetRange = TextRange(currentText.indexOf("great"), currentText.indexOf("বাংলা") + "বাংলা".length)
        viewModel.updateBlockSelection(assistBlockId, targetRange)
        viewModel.runAiAssistantAction(AiAssistantAction.IMPROVE_WRITING)
        var ticks = 0
        while (ticks < 80 && (viewModel.uiState.value.aiAssist.isLoading ||
                (viewModel.uiState.value.aiAssist.generatedResult == null && viewModel.uiState.value.aiAssist.errorMessage == null))
        ) {
            advanceUntilIdle()
            Thread.sleep(25)
            ticks++
        }
        assertEquals("ভালো বাংলা", viewModel.uiState.value.aiAssist.generatedResult)

        // Mutate block while preview is open -> stale selection guard MUST abort replacement and preserve user's edit
        viewModel.updateBlockText(assistBlockId, "Completely changed user draft before apply.")
        val appliedWhenStale = viewModel.applyAiAssistantReplaceSelection()
        assertFalse(appliedWhenStale)
        assertTrue(viewModel.uiState.value.richBlocks.first().text.contains("Completely changed user draft"))
        assertNotNull(viewModel.uiState.value.aiAssist.errorMessage)
        assertEquals("ভালো বাংলা", viewModel.uiState.value.aiAssist.generatedResult)

        // Fresh AI request when untouched succeeds cleanly
        mockServer.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"text":"Updated draft phrase"}""")
        )
        viewModel.updateBlockSelection(assistBlockId, TextRange(0, "Completely changed".length))
        viewModel.runAiAssistantAction(AiAssistantAction.IMPROVE_WRITING)
        ticks = 0
        while (ticks < 100 && (viewModel.uiState.value.aiAssist.isLoading ||
                (viewModel.uiState.value.aiAssist.generatedResult == null && viewModel.uiState.value.aiAssist.errorMessage == null))
        ) {
            advanceUntilIdle()
            Thread.sleep(25)
            ticks++
        }
        assertEquals("Updated draft phrase", viewModel.uiState.value.aiAssist.generatedResult)
        assertTrue(viewModel.applyAiAssistantReplaceSelection())
        assertTrue(viewModel.uiState.value.richBlocks.first().text.startsWith("Updated draft phrase"))
    }

    @Test
    fun `result validator recovers truncated Bengali structured JSON cleanly`() {
        val truncatedJson = """
            {
              "title": "বাংলা ব্লগে এসইও করার পূর্ণাঙ্গ গাইড",
              "seoTitle": "বাংলা ব্লগে এসইও গাইড",
              "metaDescription": "বাংলা কন্টেন্টে কীওয়ার্ড ও টেকনিক্যাল এসইও ব্যবহারের কার্যকর কৌশল জানুন।",
              "slug": "bangla-blog-seo-guide",
              "htmlContent": "<h2>ভূমিকা</h2><p>সঠিক কীওয়ার্ড রিসার্চ ও হেডিং বিন্যাস বাংলা আর্টিকেলের মান অনেক বাড়িয়ে দেয়।
        """.trimIndent()

        val recovered = resultValidator.parseAndValidateStructuredArticle(
            rawJsonOrText = truncatedJson,
            fallbackTopic = "বাংলা এসইও",
            fallbackKeyword = "বাংলা এসইও",
            modelUsed = "gemini-4-hydrogen",
            requestedWordCount = 1500
        )

        assertEquals("বাংলা ব্লগে এসইও করার পূর্ণাঙ্গ গাইড", recovered.title)
        assertEquals("bangla-blog-seo-guide", recovered.slug)
        assertTrue(recovered.htmlContent.contains("<h2>ভূমিকা</h2>"))
        assertTrue(recovered.plainText.contains("কীওয়ার্ড রিসার্চ"))
    }

    @Test
    fun `article generator testProviderConnection verifies proxy health check and maps HTTP failures`() = runTest {
        val generator = AiArticleGenerator(
            firebaseAiProvider = firebaseProvider,
            backendProxyAiProvider = backendProvider,
            promptBuilder = promptBuilder,
            resultValidator = resultValidator,
            seoAnalyzerEngine = seoAnalyzerEngine,
            preferencesRepository = preferencesRepository,
            aiHistoryDao = db.aiHistoryDao()
        )

        mockServer.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"text":"OK","modelUsed":"gpt-4o-mini"}""")
        )
        val okRes = generator.testProviderConnection(
            mode = AiProviderMode.BACKEND_OPENAI,
            backendEndpointUrl = "https://proxy.example.com/v1/generate",
            modelId = "gpt-4o-mini"
        )
        assertTrue(okRes.isSuccess)
        assertTrue(okRes.getOrNull().orEmpty().contains("Connected"))

        mockServer.enqueue(
            MockResponse().setResponseCode(403).setBody("""{"error":"forbidden","message":"App Check required"}""")
        )
        val failRes = generator.testProviderConnection(
            mode = AiProviderMode.BACKEND_GEMINI,
            backendEndpointUrl = "https://proxy.example.com/v1/generate",
            modelId = "gemini-4-hydrogen"
        )
        assertTrue(failRes.isFailure)
        assertTrue(failRes.exceptionOrNull() is AiProviderException.AuthenticationError)
    }
}
