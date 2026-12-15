package com.example.feature.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.feature.accounts.BloggerAccountsScreen
import com.example.feature.accounts.WordPressAccountsScreen
import com.example.feature.aiwriter.AiWriterScreen
import com.example.feature.articles.ArticleHistoryScreen
import com.example.feature.articles.ArticlesScreen
import com.example.feature.backup.BackupRestoreScreen
import com.example.feature.dashboard.DashboardScreen
import com.example.feature.editor.EditorScreen
import com.example.feature.publishing.PublishingManagerScreen
import com.example.feature.seo.SeoReportScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.tools.ImageSeoScreen
import com.example.feature.tools.KeywordAnalyzerScreen
import com.example.feature.tools.SeoToolsHubScreen
import com.example.feature.tools.TechnicalSeoScreen
import com.example.feature.tools.WebsiteAuditScreen

private data class TopNavItem(
    val route: AppRoute,
    val labelEn: String,
    val labelBn: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val PRIMARY_NAV_ITEMS = listOf(
    TopNavItem(AppRoute.Home, "Home", "হোম", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    TopNavItem(AppRoute.Editor(), "Editor", "এডিটর", Icons.Rounded.EditNote, Icons.Outlined.EditNote, "nav_editor"),
    TopNavItem(AppRoute.SeoTools, "SEO Tools", "টুলস", Icons.Rounded.Build, Icons.Outlined.Build, "nav_seo_tools"),
    TopNavItem(AppRoute.Articles, "Articles", "আর্টিকেল", Icons.AutoMirrored.Rounded.Article, Icons.AutoMirrored.Outlined.Article, "nav_articles"),
    TopNavItem(AppRoute.Settings, "Settings", "সেটিংস", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
)

@Composable
fun SeoStudioAppShell(
    isBengaliUi: Boolean,
    currentUserId: String,
    userEmail: String,
    userDisplayName: String,
    onSignOut: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val isTopLevel = currentDestination?.let { dest ->
        dest.hasRoute<AppRoute.Home>() ||
            dest.hasRoute<AppRoute.Editor>() ||
            dest.hasRoute<AppRoute.SeoTools>() ||
            dest.hasRoute<AppRoute.Articles>() ||
            dest.hasRoute<AppRoute.Settings>()
    } ?: true

    fun navigateTopLevel(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (isTopLevel && !useRail) {
                    NavigationBar(
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        PRIMARY_NAV_ITEMS.forEach { item ->
                            val selected = when (item.route) {
                                is AppRoute.Home -> currentDestination?.hasRoute<AppRoute.Home>() == true
                                is AppRoute.Editor -> currentDestination?.hasRoute<AppRoute.Editor>() == true
                                is AppRoute.SeoTools -> currentDestination?.hasRoute<AppRoute.SeoTools>() == true
                                is AppRoute.Articles -> currentDestination?.hasRoute<AppRoute.Articles>() == true
                                is AppRoute.Settings -> currentDestination?.hasRoute<AppRoute.Settings>() == true
                                else -> false
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.labelEn
                                    )
                                },
                                label = { Text(if (isBengaliUi) item.labelBn else item.labelEn) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (isTopLevel && useRail) {
                    NavigationRail(
                        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surface
                    ) {
                        PRIMARY_NAV_ITEMS.forEach { item ->
                            val selected = when (item.route) {
                                is AppRoute.Home -> currentDestination?.hasRoute<AppRoute.Home>() == true
                                is AppRoute.Editor -> currentDestination?.hasRoute<AppRoute.Editor>() == true
                                is AppRoute.SeoTools -> currentDestination?.hasRoute<AppRoute.SeoTools>() == true
                                is AppRoute.Articles -> currentDestination?.hasRoute<AppRoute.Articles>() == true
                                is AppRoute.Settings -> currentDestination?.hasRoute<AppRoute.Settings>() == true
                                else -> false
                            }
                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTopLevel(item.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = item.labelEn
                                    )
                                },
                                label = { Text(if (isBengaliUi) item.labelBn else item.labelEn) },
                                modifier = Modifier.testTag(item.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AppRoute.Home,
                    modifier = Modifier.weight(1f)
                ) {
                    composable<AppRoute.Home> {
                        DashboardScreen(
                            onNewArticle = { navController.navigate(AppRoute.Editor(articleId = null)) },
                            onOpenAiWriter = { navController.navigate(AppRoute.AiWriter(targetArticleId = null)) },
                            onOpenArticle = { id -> navController.navigate(AppRoute.Editor(articleId = id)) },
                            onOpenSeoAudit = { navController.navigate(AppRoute.WebsiteAudit) },
                            onOpenKeywordTools = { navController.navigate(AppRoute.KeywordAnalyzer(null)) },
                            onOpenBloggerAccounts = { navController.navigate(AppRoute.BloggerAccounts) },
                            onOpenWordPressAccounts = { navController.navigate(AppRoute.WordPressAccounts) },
                            onViewAllArticles = { navigateTopLevel(AppRoute.Articles) }
                        )
                    }

                    composable<AppRoute.Editor> {
                        EditorScreen(
                            onOpenSeoReport = { id -> navController.navigate(AppRoute.SeoAuditReport(id)) },
                            onOpenPublishing = { id -> navController.navigate(AppRoute.PublishingManager(id)) },
                            onOpenAiWriter = { id -> navController.navigate(AppRoute.AiWriter(targetArticleId = id)) }
                        )
                    }

                    composable<AppRoute.SeoTools> {
                        SeoToolsHubScreen(
                            onOpenAiWriter = { id -> navController.navigate(AppRoute.AiWriter(targetArticleId = id)) },
                            onOpenKeywordAnalyzer = { id -> navController.navigate(AppRoute.KeywordAnalyzer(id)) },
                            onOpenImageSeo = { id -> navController.navigate(AppRoute.ImageSeo(id)) },
                            onOpenTechnicalSeo = { id -> navController.navigate(AppRoute.TechnicalSeo(id)) },
                            onOpenWebsiteAudit = { navController.navigate(AppRoute.WebsiteAudit) }
                        )
                    }

                    composable<AppRoute.Articles> {
                        ArticlesScreen(
                            onNewArticle = { navController.navigate(AppRoute.Editor(articleId = null)) },
                            onOpenEditor = { id -> navController.navigate(AppRoute.Editor(articleId = id)) },
                            onOpenSeoReport = { id -> navController.navigate(AppRoute.SeoAuditReport(id)) },
                            onOpenHistory = { id -> navController.navigate(AppRoute.ArticleHistory(id)) },
                            onOpenPublishing = { id -> navController.navigate(AppRoute.PublishingManager(id)) }
                        )
                    }

                    composable<AppRoute.Settings> {
                        SettingsScreen(
                            userEmail = userEmail,
                            userDisplayName = userDisplayName,
                            onSignOut = onSignOut,
                            onOpenBloggerAccounts = { navController.navigate(AppRoute.BloggerAccounts) },
                            onOpenWordPressAccounts = { navController.navigate(AppRoute.WordPressAccounts) },
                            onOpenBackupRestore = { navController.navigate(AppRoute.BackupRestore) }
                        )
                    }

                    composable<AppRoute.SeoAuditReport> {
                        SeoReportScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.WebsiteAudit> {
                        WebsiteAuditScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.PublishingManager> {
                        PublishingManagerScreen(
                            onBack = { navController.popBackStack() },
                            onOpenBloggerAccounts = { navController.navigate(AppRoute.BloggerAccounts) },
                            onOpenWordPressAccounts = { navController.navigate(AppRoute.WordPressAccounts) }
                        )
                    }

                    composable<AppRoute.BloggerAccounts> {
                        BloggerAccountsScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.WordPressAccounts> {
                        WordPressAccountsScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.KeywordAnalyzer> {
                        KeywordAnalyzerScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.ImageSeo> {
                        ImageSeoScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.TechnicalSeo> {
                        TechnicalSeoScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.ArticleHistory> {
                        ArticleHistoryScreen(onBack = { navController.popBackStack() })
                    }

                    composable<AppRoute.BackupRestore> {
                        BackupRestoreScreen(
                            currentUserId = currentUserId,
                            onBack = { navController.popBackStack() }
                        )
                    }

                    composable<AppRoute.AiWriter> {
                        AiWriterScreen(
                            onBack = { navController.popBackStack() },
                            onOpenInEditor = { id ->
                                val hasExistingEditor = runCatching {
                                    navController.getBackStackEntry<AppRoute.Editor>()
                                }.isSuccess
                                navController.navigate(AppRoute.Editor(articleId = id)) {
                                    if (hasExistingEditor) {
                                        popUpTo<AppRoute.Editor> { inclusive = true }
                                    } else {
                                        popUpTo<AppRoute.AiWriter> { inclusive = true }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
