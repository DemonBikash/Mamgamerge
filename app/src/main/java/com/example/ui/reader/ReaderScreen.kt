package com.example.ui.reader

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ChapterMarker
import com.example.data.model.ReadingMode
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderScreen(
    viewModel: ReaderViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    var showHud by remember { mutableStateOf(true) }
    var showPageJumper by remember { mutableStateOf(false) }
    var showModeMenu by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushProgress()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF0A0B0E))
    ) {
        when {
            state.isLoading -> {
                Column(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Opening manga volume...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }

            state.errorMessage != null -> {
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = state.errorMessage ?: "Error opening PDF",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Button(onClick = onBack) {
                        Text("Back to Library")
                    }
                }
            }

            state.totalPages > 0 -> {
                if (state.readingMode == ReadingMode.VERTICAL) {
                    VerticalMangaReader(
                        viewModel = viewModel,
                        totalPages = state.totalPages,
                        initialPage = state.currentPage,
                        jumpTargetPage = state.jumpTargetPage,
                        jumpRequestId = state.jumpRequestId,
                        onToggleHud = { showHud = !showHud }
                    )
                } else {
                    HorizontalMangaReader(
                        viewModel = viewModel,
                        totalPages = state.totalPages,
                        initialPage = state.currentPage,
                        jumpTargetPage = state.jumpTargetPage,
                        jumpRequestId = state.jumpRequestId,
                        reverseRtl = state.readingMode == ReadingMode.RTL,
                        onToggleHud = { showHud = !showHud }
                    )
                }
            }
        }

        // Top HUD Bar
        AnimatedVisibility(
            visible = showHud && !state.isLoading && state.errorMessage == null,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color(0xE6111319),
                contentColor = Color.White,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("reader_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to library"
                        )
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 4.dp)
                    ) {
                        Text(
                            text = state.document?.title ?: "Manga PDF",
                            style = MaterialTheme.typography.titleSmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val chapterTitle = state.currentChapter?.title
                        Text(
                            text = if (chapterTitle != null) {
                                "$chapterTitle • ${state.readingMode.label}"
                            } else {
                                "${state.readingMode.label} • ${state.currentPage} / ${state.totalPages}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White.copy(alpha = 0.7f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    IconButton(
                        onClick = viewModel::toggleCurrentPageBookmark,
                        modifier = Modifier.testTag("reader_bookmark_button")
                    ) {
                        Icon(
                            imageVector = if (state.isCurrentPageBookmarked) {
                                Icons.Rounded.Bookmark
                            } else {
                                Icons.Outlined.BookmarkBorder
                            },
                            contentDescription = "Bookmark current page",
                            tint = if (state.isCurrentPageBookmarked) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                Color.White
                            }
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showModeMenu = true },
                            modifier = Modifier.testTag("reader_mode_button")
                        ) {
                            Icon(
                                imageVector = if (state.readingMode == ReadingMode.VERTICAL) {
                                    Icons.Rounded.SwapVert
                                } else {
                                    Icons.Rounded.SwapHoriz
                                },
                                contentDescription = "Reading direction"
                            )
                        }
                        DropdownMenu(
                            expanded = showModeMenu,
                            onDismissRequest = { showModeMenu = false }
                        ) {
                            ReadingMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (mode == state.readingMode) "${mode.label} ✓" else mode.label
                                        )
                                    },
                                    onClick = {
                                        showModeMenu = false
                                        viewModel.setReadingMode(mode)
                                    }
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = { showPageJumper = true },
                        modifier = Modifier.testTag("reader_page_jumper_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Open Page Jumper"
                        )
                    }
                }
            }
        }

        // Time Saver Banner ("You last watched 15 / 50")
        AnimatedVisibility(
            visible = state.showTimeSaverBanner,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = if (showHud) 68.dp else 12.dp, start = 16.dp, end = 16.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .widthIn(max = 520.dp)
                    .testTag("time_saver_banner")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.History,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Time Saver: You last watched ${state.initialSavedPage} / ${state.totalPages}",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = {
                            viewModel.dismissTimeSaverBanner()
                            viewModel.jumpToPage(1)
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Start p.1")
                    }
                    IconButton(onClick = viewModel::dismissTimeSaverBanner) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss Time Saver banner",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Bottom Scrubber & Page Jumper Bar
        AnimatedVisibility(
            visible = showHud && !state.isLoading && state.errorMessage == null && state.totalPages > 0,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            ReaderBottomBar(
                currentPage = state.currentPage,
                totalPages = state.totalPages,
                onJumpToPage = viewModel::jumpToPage,
                onOpenPageJumper = { showPageJumper = true }
            )
        }
    }

    if (state.showTimeSaverPromptDialog) {
        AlertDialog(
            onDismissRequest = viewModel::declineTimeSaverDialog,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
            },
            title = { Text("Time Saver") },
            text = {
                Text(
                    "You last watched page ${state.initialSavedPage} / ${state.totalPages}. Would you like to jump straight back there?"
                )
            },
            confirmButton = {
                Button(onClick = viewModel::acceptTimeSaverDialog) {
                    Text("Resume ${state.initialSavedPage} / ${state.totalPages}")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::declineTimeSaverDialog) {
                    Text("Start from Page 1")
                }
            }
        )
    }

    if (showPageJumper && state.totalPages > 0) {
        PageJumperSheet(
            currentPage = state.currentPage,
            totalPages = state.totalPages,
            lastWatchedPage = state.initialSavedPage,
            chapters = state.chapters,
            bookmarks = state.bookmarks,
            onJump = { page ->
                showPageJumper = false
                viewModel.jumpToPage(page)
            },
            onDismiss = { showPageJumper = false }
        )
    }
}

@Composable
private fun VerticalMangaReader(
    viewModel: ReaderViewModel,
    totalPages: Int,
    initialPage: Int,
    jumpTargetPage: Int,
    jumpRequestId: Long,
    onToggleHud: () -> Unit
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = (initialPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
    )

    var viewportWidthPx by remember { mutableIntStateOf(1080) }

    LaunchedEffect(jumpRequestId) {
        if (jumpRequestId > 0L) {
            val targetIdx = (jumpTargetPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            listState.scrollToItem(targetIdx)
        }
    }

    val currentVisiblePage by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val visibleItems = layoutInfo.visibleItemsInfo
            if (visibleItems.isEmpty()) {
                listState.firstVisibleItemIndex + 1
            } else {
                val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
                val centerItem = visibleItems.minByOrNull { item ->
                    val itemCenter = item.offset + item.size / 2
                    kotlin.math.abs(itemCenter - viewportCenter)
                }
                ((centerItem?.index ?: listState.firstVisibleItemIndex) + 1)
            }
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { currentVisiblePage }
            .distinctUntilChanged()
            .collect { page ->
                viewModel.onPageChanged(page)
            }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0) viewportWidthPx = size.width
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(top = 72.dp, bottom = 88.dp)
    ) {
        items(
            count = totalPages,
            key = { index -> index }
        ) { pageIndex ->
            PdfMangaPageTile(
                viewModel = viewModel,
                pageIndex = pageIndex,
                viewportWidthPx = viewportWidthPx,
                onTapCenter = onToggleHud,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun HorizontalMangaReader(
    viewModel: ReaderViewModel,
    totalPages: Int,
    initialPage: Int,
    jumpTargetPage: Int,
    jumpRequestId: Long,
    reverseRtl: Boolean,
    onToggleHud: () -> Unit
) {
    val pagerState = rememberPagerState(
        initialPage = (initialPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0)),
        pageCount = { totalPages }
    )
    var viewportWidthPx by remember { mutableIntStateOf(1080) }

    LaunchedEffect(jumpRequestId) {
        if (jumpRequestId > 0L) {
            val targetIdx = (jumpTargetPage - 1).coerceIn(0, (totalPages - 1).coerceAtLeast(0))
            if (pagerState.currentPage != targetIdx) {
                pagerState.scrollToPage(targetIdx)
            }
        }
    }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage + 1 }
            .distinctUntilChanged()
            .collect { page ->
                viewModel.onPageChanged(page)
            }
    }

    HorizontalPager(
        state = pagerState,
        reverseLayout = reverseRtl,
        beyondViewportPageCount = 1,
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { size ->
                if (size.width > 0) viewportWidthPx = size.width
            }
    ) { pageIndex ->
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            PdfMangaPageTile(
                viewModel = viewModel,
                pageIndex = pageIndex,
                viewportWidthPx = viewportWidthPx,
                onTapCenter = onToggleHud,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun PdfMangaPageTile(
    viewModel: ReaderViewModel,
    pageIndex: Int,
    viewportWidthPx: Int,
    onTapCenter: () -> Unit,
    modifier: Modifier = Modifier
) {
    var zoomScale by remember(pageIndex) { mutableFloatStateOf(1f) }
    var panOffset by remember(pageIndex) { mutableStateOf(Offset.Zero) }

    val aspectRatio by produceState(initialValue = 0.707f, key1 = pageIndex) {
        value = viewModel.getPageAspectRatio(pageIndex)
    }

    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = pageIndex, key2 = viewportWidthPx) {
        val renderWidth = (viewportWidthPx * 1.25f).roundToInt().coerceIn(720, 1500)
        value = viewModel.renderPage(pageIndex, renderWidth)
    }

    Box(
        modifier = modifier
            .aspectRatio(aspectRatio.coerceIn(0.35f, 2.5f))
            .background(Color(0xFF161820))
            .pointerInput(pageIndex) {
                detectTapGestures(
                    onTap = { onTapCenter() },
                    onDoubleTap = {
                        if (zoomScale > 1.1f) {
                            zoomScale = 1f
                            panOffset = Offset.Zero
                        } else {
                            zoomScale = 2.15f
                        }
                    }
                )
            }
            .pointerInput(pageIndex) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.count { it.pressed }
                        if (pointerCount >= 2 || zoomScale > 1.03f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val newScale = (zoomScale * zoomChange).coerceIn(1f, 3.5f)
                            zoomScale = newScale
                            if (newScale <= 1.02f) {
                                zoomScale = 1f
                                panOffset = Offset.Zero
                            } else {
                                val maxX = (size.width * (newScale - 1f)) / 2f
                                val maxY = (size.height * (newScale - 1f)) / 2f
                                val updated = panOffset + panChange
                                panOffset = Offset(
                                    x = updated.x.coerceIn(-maxX, maxX),
                                    y = updated.y.coerceIn(-maxY, maxY)
                                )
                            }
                            if (pointerCount >= 2 || zoomScale > 1.03f) {
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .clip(RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = "Manga page ${pageIndex + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoomScale
                        scaleY = zoomScale
                        translationX = panOffset.x
                        translationY = panOffset.y
                    }
            )
            if (zoomScale > 1.05f) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xCC111319),
                    contentColor = Color.White,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "%.1fx • Double-tap reset", zoomScale),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Page ${pageIndex + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.6f)
                )
            }
        }
    }
}

@Composable
private fun ReaderBottomBar(
    currentPage: Int,
    totalPages: Int,
    onJumpToPage: (Int) -> Unit,
    onOpenPageJumper: () -> Unit
) {
    var isDragging by remember { mutableStateOf(false) }
    var sliderValue by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }

    Surface(
        color = Color(0xEB111319),
        contentColor = Color.White,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                IconButton(
                    onClick = { onJumpToPage((currentPage - 1).coerceAtLeast(1)) },
                    enabled = currentPage > 1
                ) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous page")
                }

                Slider(
                    value = if (isDragging) sliderValue else currentPage.toFloat(),
                    onValueChange = { value ->
                        isDragging = true
                        sliderValue = value
                    },
                    onValueChangeFinished = {
                        isDragging = false
                        onJumpToPage(sliderValue.roundToInt().coerceIn(1, totalPages))
                    },
                    valueRange = 1f..totalPages.coerceAtLeast(1).toFloat(),
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary,
                        inactiveTrackColor = Color.White.copy(alpha = 0.25f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("reader_page_slider")
                )

                IconButton(
                    onClick = { onJumpToPage((currentPage + 1).coerceAtMost(totalPages)) },
                    enabled = currentPage < totalPages
                ) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = "Next page")
                }

                val displayPage = if (isDragging) sliderValue.roundToInt() else currentPage
                Surface(
                    onClick = onOpenPageJumper,
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.testTag("reader_page_pill")
                ) {
                    Text(
                        text = "$displayPage / $totalPages",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PageJumperSheet(
    currentPage: Int,
    totalPages: Int,
    lastWatchedPage: Int,
    chapters: List<ChapterMarker>,
    bookmarks: List<Int>,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var pageInput by remember { mutableStateOf(currentPage.toString()) }
    var selectedTab by remember { mutableIntStateOf(0) }

    val parsedPage = pageInput.toIntOrNull()
    val isValidInput = parsedPage != null && parsedPage in 1..totalPages

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Page Jumper",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    Text(
                        text = "Current: $currentPage / $totalPages • Last watched: $lastWatchedPage / $totalPages",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            // Direct Page Number Jump Input
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = pageInput,
                    onValueChange = { raw ->
                        pageInput = raw.filter { it.isDigit() }.take(5)
                    },
                    label = { Text("Go to page (1–$totalPages)") },
                    singleLine = true,
                    isError = pageInput.isNotEmpty() && !isValidInput,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(
                        onGo = {
                            if (isValidInput && parsedPage != null) {
                                onJump(parsedPage)
                            }
                        }
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("page_jumper_input")
                )

                Button(
                    onClick = {
                        if (isValidInput && parsedPage != null) {
                            onJump(parsedPage)
                        }
                    },
                    enabled = isValidInput,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("page_jumper_go_button")
                ) {
                    Text("Jump")
                }
            }

            if (totalPages > 1) {
                var sliderPage by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Slider(
                        value = sliderPage,
                        onValueChange = { value ->
                            sliderPage = value
                            pageInput = value.roundToInt().coerceIn(1, totalPages).toString()
                        },
                        valueRange = 1f..totalPages.toFloat(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("p.1", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "Preview: p.${sliderPage.roundToInt()} / $totalPages",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text("p.$totalPages", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            // Quick Step Chips
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val quickJumps = listOf(
                    "Page 1" to 1,
                    "-10" to (currentPage - 10).coerceAtLeast(1),
                    "-5" to (currentPage - 5).coerceAtLeast(1),
                    "+5" to (currentPage + 5).coerceAtMost(totalPages),
                    "+10" to (currentPage + 10).coerceAtMost(totalPages),
                    "Last ($totalPages)" to totalPages
                )
                items(quickJumps) { (label, target) ->
                    AssistChip(
                        onClick = { onJump(target) },
                        label = { Text(label) }
                    )
                }
            }

            // Tabs for Chapters & Bookmarks if present
            if (chapters.isNotEmpty() || bookmarks.isNotEmpty()) {
                val tabs = buildList {
                    if (chapters.isNotEmpty()) add("Chapters (${chapters.size})")
                    if (bookmarks.isNotEmpty()) add("Bookmarks (${bookmarks.size})")
                }
                if (tabs.size > 1) {
                    TabRow(selectedTabIndex = selectedTab) {
                        tabs.forEachIndexed { idx, title ->
                            Tab(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                text = { Text(title) }
                            )
                        }
                    }
                }

                val showingChapters = chapters.isNotEmpty() && (selectedTab == 0 || bookmarks.isEmpty())
                if (showingChapters) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(chapters) { ch ->
                            val isActive = currentPage in ch.startPage..ch.endPage
                            Surface(
                                onClick = { onJump(ch.startPage) },
                                shape = RoundedCornerShape(14.dp),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = ch.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "p.${ch.startPage}–${ch.endPage}",
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                } else {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(bookmarks) { pageNum ->
                            OutlinedButton(
                                onClick = { onJump(pageNum) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bookmark,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Page $pageNum")
                            }
                        }
                    }
                }
            }
        }
    }
}
