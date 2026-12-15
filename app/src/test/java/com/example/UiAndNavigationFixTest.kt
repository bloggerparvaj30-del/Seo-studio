package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.core.common.ConnectivityObserver
import com.example.core.database.SeoStudioDatabase
import com.example.core.preferences.AiProviderMode
import com.example.core.preferences.UserPreferencesRepository
import com.example.data.remote.ai.AiApiService
import com.example.data.remote.ai.AiRemoteDataSource
import com.example.data.remote.ai.FirebaseIdTokenProvider
import com.example.data.remote.audit.LiveSiteInspector
import com.example.data.repository.ArticleRepository
import com.example.domain.ai.AiArticleGenerator
import com.example.domain.ai.AiGenerationAction
import com.example.domain.ai.AiResultValidator
import com.example.domain.ai.ArticlePromptBuilder
import com.example.domain.ai.BackendProxyAiProvider
import com.example.domain.ai.FirebaseAiProvider
import com.example.domain.model.Article
import com.example.domain.seo.SeoAnalyzerEngine
import com.example.domain.text.MultilingualTextProcessor
import com.example.domain.tools.ImageSeoAnalyzer
import com.example.domain.tools.KeywordToolsEngine
import com.example.domain.tools.TechnicalSeoEngine
import com.example.feature.aiwriter.AiProviderSettingsSheet
import com.example.feature.aiwriter.AiWriterViewModel
import com.example.feature.tools.ImageSeoScreen
import com.example.feature.tools.SeoToolsViewModel
import com.example.feature.tools.TechnicalSeoScreen
import com.example.ui.theme.SeoStudioTheme
import com.example.ui.theme.ThemeMode
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp")
class UiAndNavigationFixTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: SeoStudioDatabase
    private lateinit var mockServer: MockWebServer
    private lateinit var articleRepository: ArticleRepository
    private lateinit var seoToolsViewModel: SeoToolsViewModel
    private lateinit var aiWriterViewModel: AiWriterViewModel
    private val testDispatcher = StandardTestDispatcher()

    private class FakeConnectivityObserver : ConnectivityObserver {
        override fun observe(): Flow<Boolean> = flowOf(false)
        override fun isCurrentlyOnline(): Boolean = false
    }

    private class FakeTokenProvider : FirebaseIdTokenProvider {
        override suspend fun requireBearerToken(forceRefresh: Boolean): String = "test-token"
    }

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, SeoStudioDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        mockServer = MockWebServer()
        mockServer.start()

        val textProcessor = MultilingualTextProcessor()
        val seoAnalyzerEngine = SeoAnalyzerEngine(textProcessor)
        val imageSeoAnalyzer = ImageSeoAnalyzer(context)
        articleRepository = ArticleRepository(
            articleDao = db.articleDao(),
            seoReportDao = db.seoReportDao(),
            textProcessor = textProcessor,
            seoAnalyzerEngine = seoAnalyzerEngine,
            imageSeoAnalyzer = imageSeoAnalyzer
        )

        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val okHttp = OkHttpClient.Builder()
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
        val apiService = Retrofit.Builder()
            .baseUrl(mockServer.url("/"))
            .client(okHttp)
            .addConverterFactory(MoshiConverterFactory.create(moshi))
            .build()
            .create(AiApiService::class.java)

        val promptBuilder = ArticlePromptBuilder()
        val resultValidator = AiResultValidator(textProcessor)
        val remoteDataSource = AiRemoteDataSource(apiService, moshi, FakeTokenProvider())
        val backendProvider = BackendProxyAiProvider(remoteDataSource, promptBuilder, resultValidator)
        val firebaseProvider = FirebaseAiProvider(context, promptBuilder, resultValidator)
        val prefsRepo = UserPreferencesRepository(context)
        val aiGenerator = AiArticleGenerator(
            firebaseAiProvider = firebaseProvider,
            backendProxyAiProvider = backendProvider,
            promptBuilder = promptBuilder,
            resultValidator = resultValidator,
            seoAnalyzerEngine = seoAnalyzerEngine,
            preferencesRepository = prefsRepo,
            aiHistoryDao = db.aiHistoryDao()
        )
        aiWriterViewModel = AiWriterViewModel(
            savedStateHandle = SavedStateHandle(),
            aiArticleGenerator = aiGenerator,
            articleRepository = articleRepository,
            preferencesRepository = prefsRepo,
            textProcessor = textProcessor
        )

        val connectivityObserver = FakeConnectivityObserver()
        seoToolsViewModel = SeoToolsViewModel(
            savedStateHandle = SavedStateHandle(),
            articleRepository = articleRepository,
            keywordToolsEngine = KeywordToolsEngine(textProcessor),
            imageSeoAnalyzer = imageSeoAnalyzer,
            technicalSeoEngine = TechnicalSeoEngine(textProcessor),
            liveSiteInspector = LiveSiteInspector(okHttp, connectivityObserver),
            connectivityObserver = connectivityObserver
        )
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        mockServer.shutdown()
        db.close()
    }

    @Test
    fun `aiProviderSettingsSheet scrolls to Test Connection and Save Config in backend mode`() {
        var testedMode: AiProviderMode? = null
        var savedMode: AiProviderMode? = null
        var savedEndpoint: String? = null
        var savedModel: String? = null

        composeRule.setContent {
            SeoStudioTheme(themeMode = ThemeMode.LIGHT) {
                AiProviderSettingsSheet(
                    currentMode = AiProviderMode.BACKEND_OPENAI,
                    currentEndpointUrl = "https://proxy.example.com/v1/ai/generate",
                    currentModelId = "gpt-4o-mini",
                    consentGranted = true,
                    isTestingConnection = false,
                    connectionTestMessage = "Connected • OpenAI (proxy.example.com / gpt-4o-mini)",
                    connectionTestError = false,
                    onTestConnection = { mode, _, _ -> testedMode = mode },
                    onDismiss = {},
                    onSave = { mode, endpoint, model ->
                        savedMode = mode
                        savedEndpoint = endpoint
                        savedModel = model
                    }
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("ai_provider_test_status").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai_provider_test_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(AiProviderMode.BACKEND_OPENAI, testedMode)

        composeRule.onNodeWithTag("ai_provider_save_btn").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(AiProviderMode.BACKEND_OPENAI, savedMode)
        assertEquals("https://proxy.example.com/v1/ai/generate", savedEndpoint)
        assertEquals("gpt-4o-mini", savedModel)
    }

    @Test
    fun `technicalSeoScreen highlights selected schema template chip and renders copy action`() = runTest(testDispatcher) {
        articleRepository.saveArticleAndAnalyze(
            Article(
                id = "art-tech-1",
                title = "Core Web Vitals Optimization",
                slug = "core-web-vitals-optimization",
                focusKeyword = "Core Web Vitals",
                htmlContent = "<h2>LCP & INP</h2><p>Technical optimization steps.</p>"
            )
        )
        advanceUntilIdle()

        composeRule.setContent {
            SeoStudioTheme(themeMode = ThemeMode.LIGHT) {
                TechnicalSeoScreen(onBack = {}, viewModel = seoToolsViewModel)
            }
        }
        var ticks = 0
        while (ticks < 80 && seoToolsViewModel.uiState.value.selectedArticle == null) {
            advanceUntilIdle()
            composeRule.waitForIdle()
            Thread.sleep(25)
            ticks++
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("schema_chip_article").performScrollTo().performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("schema_chip_article").assertIsSelected()
        composeRule.onNodeWithTag("technical_copy_schema_btn").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("technical_validation_result").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `imageSeoScreen renders article switcher chips and displays second article images`() = runTest(testDispatcher) {
        articleRepository.saveArticleAndAnalyze(
            Article(
                id = "art-no-img",
                title = "Plain Draft Without Images",
                htmlContent = "<p>Text only article</p>"
            )
        )
        articleRepository.saveArticleAndAnalyze(
            Article(
                id = "art-with-img",
                title = "Illustrated SEO Post",
                htmlContent = "<p>Hero graphic</p><img src=\"https://example.com/hero.webp\" alt=\"SEO chart\"/>"
            )
        )
        advanceUntilIdle()

        composeRule.setContent {
            SeoStudioTheme(themeMode = ThemeMode.LIGHT) {
                ImageSeoScreen(onBack = {}, viewModel = seoToolsViewModel)
            }
        }
        var ticks = 0
        while (ticks < 80 && seoToolsViewModel.uiState.value.articles.size < 2) {
            advanceUntilIdle()
            composeRule.waitForIdle()
            Thread.sleep(25)
            ticks++
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Illustrated SEO Post", substring = true).performClick()
        advanceUntilIdle()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Total Images: 1").assertIsDisplayed()
    }

    @Test
    fun `aiWriterViewModel keeps validation error inside sheet and runs snippet creation`() = runTest(testDispatcher) {
        aiWriterViewModel.openProviderSettings()
        aiWriterViewModel.saveProviderSettings(
            mode = AiProviderMode.BACKEND_OPENAI,
            endpointUrl = "http://insecure.example.com/ai",
            modelId = "gpt-4o-mini"
        )
        advanceUntilIdle()

        // Must report inside sheet via providerSaveError and keep main screen errorMessage clean
        assertTrue(aiWriterViewModel.uiState.value.providerSaveError?.isNotBlank() == true)
        assertNull(aiWriterViewModel.uiState.value.errorMessage)

        // Generate an outline snippet and open it as a new editor draft
        val prefs = UserPreferencesRepository(context)
        prefs.setAiProviderMode(AiProviderMode.BACKEND_OPENAI)
        prefs.setAiBackendEndpointUrl("https://proxy.example.com/v1/generate")
        prefs.setAiModelId("gpt-4o-mini")
        prefs.grantAiConsentForCurrentDestination()
        advanceUntilIdle()

        mockServer.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"text":"<h2>Outline Section</h2><p>Key takeaways.</p>"}""")
        )
        aiWriterViewModel.updateTopic("Android SEO Outline")
        aiWriterViewModel.runAction(AiGenerationAction.GENERATE_OUTLINE)

        var ticks = 0
        while (ticks < 80 && aiWriterViewModel.uiState.value.lastSnippetOutput == null) {
            advanceUntilIdle()
            Thread.sleep(20)
            ticks++
        }
        assertTrue(aiWriterViewModel.uiState.value.lastSnippetOutput?.contains("Outline Section") == true)

        var createdId: String? = null
        aiWriterViewModel.applySnippetToArticle(createNew = true) { createdId = it }
        ticks = 0
        while (ticks < 60 && createdId == null) {
            advanceUntilIdle()
            Thread.sleep(20)
            ticks++
        }
        val saved = articleRepository.getArticleById(createdId!!)
        assertEquals("Android SEO Outline", saved?.title)
        assertTrue(saved?.htmlContent?.contains("Outline Section") == true)
    }
}
