package com.trewsmith.capcheck

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.trewsmith.capcheck.ui.theme.CapCheckTheme
import com.trewsmith.capcheck.work.PriceAlertWorker
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val preferencesManager = remember { PreferencesManager(context) }
            val isDarkMode by preferencesManager.isDarkModeFlow.collectAsStateWithLifecycle(initialValue = false)

            CapCheckTheme(darkTheme = isDarkMode) {
                var appReady by remember { mutableStateOf(false) }
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                val notificationPermissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission()
                ) { granted ->
                    if (!granted) {
                        scope.launch {
                            snackbarHostState.showSnackbar("Notifications are off. You can enable them in Settings anytime.")
                        }
                    }
                }
                
                LaunchedEffect(Unit) {
                    ErrorHandler.errors.collectLatest { message ->
                        snackbarHostState.showSnackbar(message)
                    }
                }

                LaunchedEffect(Unit) {
                    delay(1000)
                    appReady = true
                }

                if (!appReady) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("CapCheck", fontSize = 32.sp, fontWeight = FontWeight.Bold)
                            Spacer(modifier = Modifier.height(16.dp))
                            CircularProgressIndicator()
                        }
                    }
                } else {
                    val authViewModel: AuthViewModel = viewModel()
                    val user by authViewModel.user.collectAsStateWithLifecycle()
                    // Persisted in DataStore so onboarding survives rotation, process death and relaunch.
                    // null = not loaded yet, so we don't flash onboarding at returning users.
                    val onboardingDoneFlow = remember(preferencesManager) {
                        preferencesManager.onboardingDoneFlow.map<Boolean, Boolean?> { it }
                    }
                    val onboardingDone by onboardingDoneFlow.collectAsStateWithLifecycle(initialValue = null)
                    val onboardingCompleted = onboardingDone == true

                    if (user == null) {
                        AuthScreen(authViewModel = authViewModel)
                    } else if (onboardingDone == null) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    } else if (!onboardingCompleted) {
                        OnboardingScreen(onFinished = {
                            scope.launch { preferencesManager.setOnboardingDone() }
                        })
                    } else {
                        LaunchedEffect(user?.uid, onboardingCompleted) {
                            if (!onboardingCompleted) return@LaunchedEffect
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.POST_NOTIFICATIONS
                                ) == PackageManager.PERMISSION_GRANTED
                                if (!granted) {
                                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                }
                            }
                        }

                        LaunchedEffect(user?.uid) {
                            val constraints = Constraints.Builder()
                                .setRequiredNetworkType(NetworkType.CONNECTED)
                                .build()
                            val request = PeriodicWorkRequestBuilder<PriceAlertWorker>(15, TimeUnit.MINUTES)
                                .setConstraints(constraints)
                                .build()
                            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                                "price-alerts",
                                ExistingPeriodicWorkPolicy.UPDATE,
                                request
                            )
                        }

                        val stockViewModel: StockViewModel = viewModel(factory = StockViewModelFactory(preferencesManager))
                        val portfolioViewModel: PortfolioViewModel = viewModel(factory = PortfolioViewModelFactory(preferencesManager))
                        val watchlistViewModel: WatchlistViewModel = viewModel()
                        val aiViewModel: AiViewModel = viewModel()
                        val termsViewModel: TermsViewModel = viewModel()
                        
                        val holdings by portfolioViewModel.holdings.collectAsStateWithLifecycle()
                        val watchlist by watchlistViewModel.watchlist.collectAsStateWithLifecycle()
                        val favoritedTerms by termsViewModel.favoritedTerms.collectAsStateWithLifecycle()
                        
                        var selectedTab by remember { mutableIntStateOf(0) }

                        LaunchedEffect(selectedTab) {
                            if (selectedTab == 1) {
                                // Refresh cached previous-close prices whenever user returns to Portfolio.
                                portfolioViewModel.loadHoldings(showLoading = false)
                            }
                        }
                        
                        val screenTitle = when(selectedTab) {
                            0 -> "Search"
                            1 -> "Portfolio"
                            2 -> "Watchlist"
                            3 -> "Learn"
                            4 -> "Settings"
                            else -> "CapCheck"
                        }

                        Scaffold(
                            snackbarHost = { SnackbarHost(snackbarHostState) },
                            topBar = {
                                CapCheckTopBar(
                                    title = screenTitle,
                                    showBackButton = false,
                                    onBackClick = null,
                                    actions = {}
                                )
                            },
                            bottomBar = {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = selectedTab == 0,
                                        onClick = { selectedTab = 0 },
                                        icon = { Icon(Icons.Default.Search, contentDescription = "Search stocks") },
                                        label = {
                                            androidx.compose.animation.AnimatedVisibility(visible = selectedTab == 0) {
                                                Text("Search")
                                            }
                                        },
                                        alwaysShowLabel = false
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 1,
                                        onClick = { selectedTab = 1 },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (holdings.isNotEmpty()) {
                                                        Badge { Text(holdings.size.toString()) }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.AutoMirrored.Filled.List, contentDescription = "My Portfolio")
                                            }
                                        },
                                        label = {
                                            androidx.compose.animation.AnimatedVisibility(visible = selectedTab == 1) {
                                                Text("Portfolio")
                                            }
                                        },
                                        alwaysShowLabel = false
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 2,
                                        onClick = { selectedTab = 2 },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (watchlist.isNotEmpty()) {
                                                        Badge { Text(watchlist.size.toString()) }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Default.Star, contentDescription = "Watchlist")
                                            }
                                        },
                                        label = {
                                            androidx.compose.animation.AnimatedVisibility(visible = selectedTab == 2) {
                                                Text("Watchlist")
                                            }
                                        },
                                        alwaysShowLabel = false
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 3,
                                        onClick = { selectedTab = 3 },
                                        icon = {
                                            BadgedBox(
                                                badge = {
                                                    if (favoritedTerms.isNotEmpty()) {
                                                        Badge { Text(favoritedTerms.size.toString()) }
                                                    }
                                                }
                                            ) {
                                                Icon(Icons.Default.Book, contentDescription = "Learn financial terms")
                                            }
                                        },
                                        label = {
                                            androidx.compose.animation.AnimatedVisibility(visible = selectedTab == 3) {
                                                Text("Learn")
                                            }
                                        },
                                        alwaysShowLabel = false
                                    )
                                    NavigationBarItem(
                                        selected = selectedTab == 4,
                                        onClick = { selectedTab = 4 },
                                        icon = { Icon(Icons.Default.Settings, contentDescription = "App settings") },
                                        label = {
                                            androidx.compose.animation.AnimatedVisibility(visible = selectedTab == 4) {
                                                Text("Settings")
                                            }
                                        },
                                        alwaysShowLabel = false
                                    )
                                }
                            }
                        ) { padding ->
                            Box(modifier = Modifier.padding(padding)) {
                                when (selectedTab) {
                                        0 -> SearchNavigation(
                                            stockViewModel = stockViewModel,
                                            watchlistViewModel = watchlistViewModel,
                                            portfolioViewModel = portfolioViewModel,
                                            snackbarHostState = snackbarHostState,
                                            scope = scope
                                        )
                                        1 -> {
                                            val portfolioNavController = rememberNavController()
                                            NavHost(navController = portfolioNavController, startDestination = "list") {
                                                composable("list") {
                                                    PortfolioScreen(
                                                        portfolioViewModel = portfolioViewModel,
                                                        aiViewModel = aiViewModel,
                                                        watchlist = watchlist,
                                                        onHoldingClick = { holding ->
                                                            portfolioNavController.navigate("detail/${holding.symbol}")
                                                        },
                                                        snackbarHostState = snackbarHostState,
                                                        scope = scope
                                                    )
                                                }
                                                composable("detail/{symbol}") { backStackEntry ->
                                                    val symbol = backStackEntry.arguments?.getString("symbol")
                                                    val holding = holdings.find { it.symbol == symbol }
                                                    holding?.let {
                                                        HoldingDetailScreen(
                                                            holding = it, 
                                                            onBack = { portfolioNavController.popBackStack() }, 
                                                            portfolioViewModel = portfolioViewModel
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        2 -> WatchlistScreen(
                                            watchlistViewModel = watchlistViewModel,
                                            snackbarHostState = snackbarHostState,
                                            scope = scope,
                                            onNavigateToDetail = { symbol ->
                                                selectedTab = 0
                                                stockViewModel.fetchStockPrice(symbol)
                                            }
                                        )
                                        3 -> TermsScreen(termsViewModel = termsViewModel)
                                        4 -> SettingsScreen(
                                            isDarkMode = isDarkMode,
                                            onToggleDarkMode = { scope.launch { preferencesManager.setDarkMode(!isDarkMode) } },
                                            onClearHistory = { stockViewModel.clearHistory() },
                                            onSignOut = { authViewModel.signOut() }
                                        )
                                    }
                            }
                        }
                    }
                }
            }
        }
    }
}
