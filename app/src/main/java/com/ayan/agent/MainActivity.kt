package com.ayan.agent

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.ayan.agent.codec.AudioCodecBridge
import com.ayan.agent.data.SettingsStore
import com.ayan.agent.data.github.GitHubConnector
import com.ayan.agent.data.provider.OllamaConnector
import com.ayan.agent.ui.screens.ChatDetailScreen
import com.ayan.agent.ui.screens.CodeEditorScreen
import com.ayan.agent.ui.screens.DeveloperInfoScreen
import com.ayan.agent.ui.screens.HomeScreen
import com.ayan.agent.ui.screens.LoadingScreen
import com.ayan.agent.ui.screens.SetupScreen
import com.ayan.agent.ui.screens.SuccessScreen
import com.ayan.agent.ui.theme.AyanAgentTheme
import com.ayan.agent.ui.theme.resolveAppDarkTheme

/**
 * Ayan Agent — entry point.
 * Flow: Loading -> Setup -> Success -> Home
 * (Home = Chat / Terminal / Settings) + Chat Detail + Code Editor.
 */
class MainActivity : ComponentActivity() {
    private val pendingOpenSessionId = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AudioCodecBridge.warmAudioBuffer(applicationContext)
        handleIncomingIntent(intent)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val store = remember(context) { SettingsStore(context) }
            val themeMode by store.themeMode.collectAsState(initial = "system")
            val accentTheme by store.accentTheme.collectAsState(initial = "dynamic")
            val isDark = resolveAppDarkTheme(themeMode)

            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }

            AyanAgentTheme(
                themeMode = themeMode,
                accentTheme = accentTheme
            ) {
                AyanAgentNav(
                    openSessionId = pendingOpenSessionId.value,
                    onConsumedOpenSession = { pendingOpenSessionId.value = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        OllamaConnector.onAppResumed(this)
        GitHubConnector.onAppResumed(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            OllamaConnector.onAppResumed(this)
            GitHubConnector.onAppResumed(this)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        intent?.data?.let { uri ->
            GitHubConnector.handleCallbackUri(this, uri)
        }
        intent?.getStringExtra(EXTRA_OPEN_SESSION_ID)?.let { sid ->
            pendingOpenSessionId.value = sid
        }
        if (intent?.getBooleanExtra(EXTRA_OLLAMA_CONNECTED, false) == true) {
            val acct = intent.getStringExtra(EXTRA_OLLAMA_ACCOUNT).orEmpty()
            val msg = if (acct.isNotBlank()) {
                "Ollama ($acct) সংযুক্ত হয়েছে এবং মডেল লোড হয়েছে"
            } else {
                "Ollama সংযুক্ত হয়েছে এবং মডেল লোড হয়েছে"
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            intent.removeExtra(EXTRA_OLLAMA_CONNECTED)
        }
        if (intent?.getBooleanExtra(EXTRA_GITHUB_CONNECTED, false) == true) {
            val user = intent.getStringExtra(EXTRA_GITHUB_USERNAME).orEmpty()
            val msg = if (user.isNotBlank()) {
                "GitHub সংযুক্ত হয়েছে (@$user)"
            } else {
                "GitHub সফলভাবে সংযুক্ত হয়েছে"
            }
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            intent.removeExtra(EXTRA_GITHUB_CONNECTED)
        }
    }

    companion object {
        const val EXTRA_OPEN_SESSION_ID = "open_session_id"
        const val EXTRA_OLLAMA_CONNECTED = "ollama_connected"
        const val EXTRA_OLLAMA_ACCOUNT = "ollama_account"
        const val EXTRA_GITHUB_CONNECTED = "github_connected"
        const val EXTRA_GITHUB_USERNAME = "github_username"
    }
}

object Routes {
    const val LOADING = "loading"
    const val SETUP = "setup"
    const val SUCCESS = "success"
    const val HOME = "home"
    const val CHAT_DETAIL = "chat/{sessionId}"
    const val EDITOR = "editor"
    const val DEVELOPER_INFO = "developer_info"

    fun chatRoute(sessionId: String): String = "chat/${Uri.encode(sessionId)}"
}

@Composable
fun AyanAgentNav(
    openSessionId: String? = null,
    onConsumedOpenSession: () -> Unit = {}
) {
    val navController = rememberNavController()
    val transitionSpec = tween<androidx.compose.ui.unit.IntOffset>(
        durationMillis = 240,
        easing = FastOutSlowInEasing
    )
    val fadeSpec = tween<Float>(durationMillis = 200)

    LaunchedEffect(openSessionId) {
        val sid = openSessionId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val curRoute = navController.currentDestination?.route
        if (curRoute != null && curRoute != Routes.LOADING && curRoute != Routes.SETUP) {
            navController.navigate(Routes.chatRoute(sid)) {
                launchSingleTop = true
            }
            onConsumedOpenSession()
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.LOADING,
        enterTransition = {
            slideInHorizontally(animationSpec = transitionSpec) { it / 5 } + fadeIn(fadeSpec)
        },
        exitTransition = {
            slideOutHorizontally(animationSpec = transitionSpec) { -it / 6 } + fadeOut(fadeSpec)
        },
        popEnterTransition = {
            slideInHorizontally(animationSpec = transitionSpec) { -it / 5 } + fadeIn(fadeSpec)
        },
        popExitTransition = {
            slideOutHorizontally(animationSpec = transitionSpec) { it / 5 } + fadeOut(fadeSpec)
        }
    ) {
        composable(
            route = Routes.LOADING,
            enterTransition = { fadeIn(fadeSpec) },
            exitTransition = { fadeOut(fadeSpec) }
        ) {
            LoadingScreen(
                onFinished = { setupDone ->
                    val target = if (setupDone) Routes.HOME else Routes.SETUP
                    navController.navigate(target) {
                        popUpTo(Routes.LOADING) { inclusive = true }
                    }
                    val sid = openSessionId?.takeIf { it.isNotBlank() }
                    if (setupDone && sid != null) {
                        navController.navigate(Routes.chatRoute(sid)) {
                            launchSingleTop = true
                        }
                        onConsumedOpenSession()
                    }
                }
            )
        }
        composable(Routes.SETUP) {
            SetupScreen(
                onSetupComplete = {
                    navController.navigate(Routes.SUCCESS) {
                        popUpTo(Routes.SETUP) { inclusive = true }
                    }
                }
            )
        }
        composable(Routes.SUCCESS) {
            SuccessScreen(
                onContinue = {
                    navController.navigate(Routes.HOME) {
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(Routes.HOME) {
            HomeScreen(navController = navController)
        }
        composable(
            route = Routes.CHAT_DETAIL,
            arguments = listOf(navArgument("sessionId") { type = NavType.StringType })
        ) { backStackEntry ->
            val sessionId = backStackEntry.arguments?.getString("sessionId").orEmpty()
            ChatDetailScreen(
                sessionId = sessionId,
                onBack = { navController.popBackStack() },
                onOpenEditor = { navController.navigate(Routes.EDITOR) }
            )
        }
        composable(Routes.EDITOR) {
            CodeEditorScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.DEVELOPER_INFO) {
            DeveloperInfoScreen(onBack = { navController.popBackStack() })
        }
    }
}
