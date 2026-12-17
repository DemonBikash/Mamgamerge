package com.example.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.di.AppContainer
import com.example.ui.library.LibraryScreen
import com.example.ui.library.LibraryViewModel
import com.example.ui.merge.MergeScreen
import com.example.ui.merge.MergeViewModel
import com.example.ui.reader.ReaderScreen
import com.example.ui.reader.ReaderViewModel
import kotlinx.serialization.Serializable

@Serializable
data object LibraryRoute

@Serializable
data object MergeRoute

@Serializable
data class ReaderRoute(val documentId: Long)

@Composable
fun MangaBindApp(
    appContainer: AppContainer,
    initialDocumentId: Long? = null,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val isReaderScreen = currentDestination?.hasRoute<ReaderRoute>() == true
    val isLibrarySelected = currentDestination?.hasRoute<LibraryRoute>() == true
    val isMergeSelected = currentDestination?.hasRoute<MergeRoute>() == true

    LaunchedEffect(initialDocumentId) {
        if (initialDocumentId != null && initialDocumentId > 0L) {
            navController.navigate(ReaderRoute(initialDocumentId))
        }
    }

    val navigateToLibrary: () -> Unit = {
        navController.navigate(LibraryRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val navigateToMerge: () -> Unit = {
        navController.navigate(MergeRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp && !isReaderScreen

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface
                ) {
                    NavigationRailItem(
                        selected = isLibrarySelected,
                        onClick = navigateToLibrary,
                        icon = {
                            Icon(
                                imageVector = if (isLibrarySelected) {
                                    Icons.AutoMirrored.Rounded.MenuBook
                                } else {
                                    Icons.AutoMirrored.Outlined.MenuBook
                                },
                                contentDescription = "Library"
                            )
                        },
                        label = { Text("Library") }
                    )
                    NavigationRailItem(
                        selected = isMergeSelected,
                        onClick = navigateToMerge,
                        icon = {
                            Icon(
                                imageVector = if (isMergeSelected) {
                                    Icons.Rounded.Layers
                                } else {
                                    Icons.Outlined.Layers
                                },
                                contentDescription = "Merge Studio"
                            )
                        },
                        label = { Text("Merge") }
                    )
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!isReaderScreen && !useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            NavigationBarItem(
                                selected = isLibrarySelected,
                                onClick = navigateToLibrary,
                                icon = {
                                    Icon(
                                        imageVector = if (isLibrarySelected) {
                                            Icons.AutoMirrored.Rounded.MenuBook
                                        } else {
                                            Icons.AutoMirrored.Outlined.MenuBook
                                        },
                                        contentDescription = "Library"
                                    )
                                },
                                label = { Text("Library") },
                                modifier = Modifier.testTag("nav_library_tab")
                            )
                            NavigationBarItem(
                                selected = isMergeSelected,
                                onClick = navigateToMerge,
                                icon = {
                                    Icon(
                                        imageVector = if (isMergeSelected) {
                                            Icons.Rounded.Layers
                                        } else {
                                            Icons.Outlined.Layers
                                        },
                                        contentDescription = "Merge Studio"
                                    )
                                },
                                label = { Text("Merge Studio") },
                                modifier = Modifier.testTag("nav_merge_tab")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = LibraryRoute
                    ) {
                        composable<LibraryRoute> {
                            val libraryViewModel: LibraryViewModel = viewModel(
                                factory = LibraryViewModel.factory(appContainer.repository)
                            )
                            LibraryScreen(
                                viewModel = libraryViewModel,
                                onOpenReader = { docId ->
                                    navController.navigate(ReaderRoute(docId))
                                },
                                onNavigateToMerge = navigateToMerge
                            )
                        }

                        composable<MergeRoute> {
                            val mergeViewModel: MergeViewModel = viewModel(
                                factory = MergeViewModel.factory(appContainer.repository)
                            )
                            MergeScreen(
                                viewModel = mergeViewModel,
                                onOpenReader = { docId ->
                                    navController.navigate(ReaderRoute(docId))
                                }
                            )
                        }

                        composable<ReaderRoute> { backStackEntry ->
                            val route = backStackEntry.toRoute<ReaderRoute>()
                            val readerViewModel: ReaderViewModel = viewModel(
                                key = "reader_${route.documentId}",
                                factory = ReaderViewModel.factory(
                                    documentId = route.documentId,
                                    repository = appContainer.repository
                                )
                            )
                            ReaderScreen(
                                viewModel = readerViewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }
}
