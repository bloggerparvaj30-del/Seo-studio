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
import com.example.data.repository.ArticleRepository
import com.example.domain.ai.AiArticleGenerator
import com.example.domain.ai.AiArticleRequest
import com.example.domain.ai.AiAssistRequest
import com.example.domain.ai.AiAssistantAction
import com.example.domain.ai.AiLanguage
import com.example.domain.ai.AiProviderConfig
import com.example.domain.ai.AiProviderException
import com.example.domain.ai.AiResultValidator
import com.example.domain.ai.AiTone
import com.example.domain.ai.AiWritingAssistant
import com.example.domain.ai.AiWritingStyle
import com.example.domain.ai.ArticlePromptBuilder
import com.example.domain.ai.BackendProxyAiProvider
import com.example.domain.ai.FirebaseAiProvider
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import com.example.domain.tools.ImageSeoAnalyzer
import com.example.feature.editor.EditorViewModel
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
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

    private val testDispatcher = StandardTestDispatcher()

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
                // Redirect HTTPS test calls cleanly to local MockWebServer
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
        textProcessor = MultilingualTextProcessor()
        seoAnalyzerEngine = SeoAnalyzerEngine(textProcessor)
        promptBuilder = ArticlePromptBuilder()
        resultValidator = AiResultValidator(textProcessor)
        aiRemoteDataSource = AiRemoteDataSource(context, apiService, moshi)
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
    fun `prompt builder formats Bengali and English briefs cleanly`() {
        val bnPrompt = promptBuilder.buildStructuredArticlePrompt(
            AiArticleRequest(
                topic = "বাংলায় এসইও করার নিয়ম",
                primaryKeyword = "বাংলায় এসইও",
                secondaryKeywords = listOf("কীওয়ার্ড রিসার্চ", "অন-পেজ এসইও"),
                language = AiLanguage.BENGALI,
                targetWordCount = 1500,
                tone = AiTone.INFORMATIVE,
                writingStyle = AiWritingStyle.HOW_TO
            )
        )
        assertTrue(bnPrompt.contains("Bengali (বাংলা)"))
        assertTrue(bnPrompt.contains("1500 words"))
        assertTrue(bnPrompt.contains("বাংলায় এসইও"))
        assertTrue(promptBuilder.buildArticleSystemInstruction(AiLanguage.BENGALI).contains("প্রমিত বাংলা"))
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
            modelUsed = "gemini-4-hydrogen"
        )
        assertEquals("Android App SEO Guide", parsed.title)
        assertEquals("android-app-seo-guide", parsed.slug)
        assertFalse(parsed.htmlContent.contains("<script>"))
        assertTrue(parsed.htmlContent.contains("<h2>Overview</h2>"))

        var threwInvalid = false
        try {
            resultValidator.parseAndValidateStructuredArticle("{not json", "Topic", "kw", "m")
        } catch (e: AiProviderException.InvalidResponse) {
            threwInvalid = true
        }
        assertTrue(threwInvalid)
    }

    @Test
    fun `generator enforces consent and validates unconfigured backend endpoint`() = runTest {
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
        } catch (e: AiProviderException.ConsentRequired) {
            consentThrew = true
        }
        assertTrue(consentThrew)

        var endpointThrew = false
        try {
            generator.generateFullArticle(
                request = AiArticleRequest(topic = "Test Topic", primaryKeyword = "Test"),
                overrideConfig = AiProviderConfig(
                    mode = AiProviderMode.BACKEND_OPENAI,
                    backendEndpointUrl = "",
                    consentGranted = true
                )
            )
        } catch (e: AiProviderException.UnconfiguredEndpoint) {
            endpointThrew = true
        }
        assertTrue(endpointThrew)
    }

    @Test
    fun `backend proxy generates article, evaluates SEO score, saves history, and handles HTTP 429`() = runTest {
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
            request = AiArticleRequest(topic = "Technical SEO", primaryKeyword = "Technical SEO"),
            overrideConfig = AiProviderConfig(
                mode = AiProviderMode.BACKEND_OPENAI,
                backendEndpointUrl = "https://proxy.example.com/v1/generate",
                modelId = "gpt-4o-mini",
                consentGranted = true
            )
        )
        assertNotNull(generated.seoReport)
        assertTrue((generated.seoReport?.totalScore ?: 0) > 0)
        assertEquals("gpt-4o-mini", generated.modelUsed)

        // Rate limit 429 test
        mockServer.enqueue(
            MockResponse().setResponseCode(429).setBody("""{"error":"rate_limit","message":"Too many requests"}""")
        )
        var rateLimited = false
        try {
            generator.generateFullArticle(
                request = AiArticleRequest(topic = "Technical SEO", primaryKeyword = "Technical SEO"),
                overrideConfig = AiProviderConfig(
                    mode = AiProviderMode.BACKEND_OPENAI,
                    backendEndpointUrl = "https://proxy.example.com/v1/generate",
                    consentGranted = true
                )
            )
        } catch (e: AiProviderException.RateLimited) {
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
                config = AiProviderConfig(
                    mode = AiProviderMode.BACKEND_GEMINI,
                    backendEndpointUrl = "https://proxy.example.com/v1/generate",
                    consentGranted = true
                )
            )
        }
        delay(50)
        job.cancelAndJoin()
        assertTrue(job.isCancelled)
    }

    @Test
    fun `editor viewmodel applies selection formatting, rich find-replace, undo-redo, and preview-before-apply ai assistant`() = runTest {
        preferencesRepository.setAiConsentGranted(true)
        preferencesRepository.setAiProviderMode(AiProviderMode.BACKEND_OPENAI)
        preferencesRepository.setAiBackendEndpointUrl("https://proxy.example.com/v1/generate")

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
        advanceUntilIdle()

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

        // Undo restores "today"
        viewModel.undo()
        assertTrue(viewModel.uiState.value.htmlSource.contains("today."))

        // AI Assistant preview-before-apply does NOT overwrite article until user confirms Replace Selection
        mockServer.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"text":"ভালো বাংলা"}""")
        )
        viewModel.updateBlockSelection(blockId, TextRange(6, 17))
        viewModel.runAiAssistantAction(AiAssistantAction.IMPROVE_WRITING)
        var ticks = 0
        while (ticks < 80 && (viewModel.uiState.value.aiAssist.isLoading ||
                (viewModel.uiState.value.aiAssist.generatedResult == null && viewModel.uiState.value.aiAssist.errorMessage == null))
        ) {
            advanceUntilIdle()
            Thread.sleep(25)
            ticks++
        }

        val assistState = viewModel.uiState.value.aiAssist
        assertNull(assistState.errorMessage)
        assertEquals("ভালো বাংলা", assistState.generatedResult)
        // Document unchanged while in preview state
        assertTrue(viewModel.uiState.value.richBlocks.first().text.contains("great বাংলা"))

        viewModel.applyAiAssistantReplaceSelection()
        assertTrue(viewModel.uiState.value.richBlocks.first().text.contains("ভালো বাংলা"))
        assertNull(viewModel.uiState.value.aiAssist.generatedResult)
    }
}
