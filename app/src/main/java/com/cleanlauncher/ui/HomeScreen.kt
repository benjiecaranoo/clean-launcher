package com.cleanlauncher.ui

import android.graphics.BitmapFactory
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import com.cleanlauncher.LauncherUiState
import com.cleanlauncher.R
import com.cleanlauncher.model.AppEntry
import com.cleanlauncher.ui.components.AppIconTile
import com.cleanlauncher.ui.components.ClockHeader
import com.cleanlauncher.ui.components.DragOverlayState
import com.cleanlauncher.ui.components.DraggableAppTile
import com.cleanlauncher.ui.theme.LocalPalette

/** Live reshuffles are throttled so a fast drag never rebuilds the grid every frame. */
private const val REFLOW_INTERVAL_MS = 90L
private val ROW_SPACING = 12.dp
private val GRID_TOP_PADDING = 20.dp
private val DOCK_DROP_EXTRA = 32.dp
/** How close to the bottom of the screen a swipe has to start to open the search. */
private const val SEARCH_EDGE_FRACTION = 0.85f

/** Reads the picture the user picked as the background, small enough to be quick. */
private fun decodeWallpaper(path: String, maxPx: Int): ImageBitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    if (bounds.outWidth <= 0) return@runCatching null
    var sample = 1
    while (bounds.outWidth / sample > maxPx || bounds.outHeight / sample > maxPx) {
        sample *= 2
    }
    val bitmap = BitmapFactory.decodeFile(
        path,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return@runCatching null
    bitmap.asImageBitmap()
}.getOrNull()

@Composable
fun HomeScreen(
    state: LauncherUiState,
    onLaunch: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onReorder: (List<AppEntry>) -> Unit,
    onSetDockSlot: (Int, AppEntry) -> Unit,
    onReorderDock: (List<AppEntry>) -> Unit,
    onDropIntoFolder: (String, AppEntry) -> Unit,
    dragOverlay: DragOverlayState,
    onOpenDrawer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHomeSettings: () -> Unit,
    /** Opens the search overlay. */
    onOpenSearch: () -> Unit,
    /** Opens the app switcher, the apps that were opened last. */
    onOpenRecents: () -> Unit = {},
    /** True while several icons are picked. */
    selectionMode: Boolean = false,
    /** The icons that are picked. */
    selectedKeys: Set<String> = emptySet(),
    /** Picks an icon, or unpicks it. */
    onToggleSelect: (AppEntry) -> Unit = {},
    /** The dock is hidden while the app library is open. */
    showDock: Boolean = true,
    /** The dock sits on the right, for left-handed use. */
    dockOnRight: Boolean = false,
    /** The icons move down, so they can be reached with one thumb. */
    oneHanded: Boolean = false,
    /** The icons buzz when they are picked up. */
    haptics: Boolean = true,
    /** The apps that fit the hour of the day. */
    suggestedApps: List<AppEntry> = emptyList(),
    /** The apps that are opened the most. */
    mostUsedApps: List<AppEntry> = emptyList(),
    /** The heading of the row of suggestions. */
    suggestionTitle: String = "",
    /** The heading of the row of most used apps. */
    mostUsedTitle: String = "",
) {
    val palette = LocalPalette.current
    val settings = state.settings
    val hapticsFeedback = LocalHapticFeedback.current
    var dragDistance by remember { mutableFloatStateOf(0f) }
    var startedLow by remember { mutableStateOf(false) }

    // Dock drop target, tracked in root coordinates while a grid icon is being dragged.
    var dockBounds by remember { mutableStateOf(Rect.Zero) }
    var dockHoverSlot by remember { mutableStateOf<Int?>(null) }

    // The picture the user picked as the background of the home screen.
    val wallpaper = remember(settings.wallpaperPath) {
        settings.wallpaperPath?.let { decodeWallpaper(it, 1080) }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        if (wallpaper != null) {
            Image(
                bitmap = wallpaper,
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .blur(if (settings.wallpaperBlur) 14.dp else 0.dp),
                contentScale = ContentScale.Crop,
            )
            // The picture can be darkened, so the icons stay readable.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = settings.wallpaperDim)),
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                // Scrim keeps icons and labels readable on any wallpaper.
                .background(
                    Brush.verticalGradient(
                        0f to palette.scrimTop,
                        0.35f to palette.scrimMid,
                        1f to palette.scrimBottom,
                    )
                )
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            dragDistance = 0f
                            startedLow = offset.y > size.height * SEARCH_EDGE_FRACTION
                        },
                        onVerticalDrag = { _, dragAmount -> dragDistance += dragAmount },
                        onDragEnd = {
                            // A swipe up from the very bottom opens the search, a swipe
                            // up from anywhere else opens the app library.
                            if (dragDistance < -48.dp.toPx()) {
                                if (startedLow) onOpenSearch() else onOpenDrawer()
                            }
                            dragDistance = 0f
                            startedLow = false
                        },
                    )
                }
                .pointerInput(Unit) {
                    // A swipe up from the bottom edge opens the search, even when it
                    // starts on the dock.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val screenHeight = size.height.toFloat()
                        var travelled = 0f
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.isConsumed) break
                            travelled += change.positionChange().y
                            if (!change.pressed) break
                        }
                        if (travelled < -70f && down.position.y > screenHeight * SEARCH_EDGE_FRACTION) {
                            onOpenSearch()
                        }
                    }
                }
                .systemBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
            if (settings.showClock) {
                ClockHeader(
                    modifier = Modifier.padding(top = 32.dp),
                    onOpenSettings = onOpenSettings,
                    onOpenRecents = onOpenRecents,
                )
            } else {
                Spacer(Modifier.height(48.dp))
            }

            if (settings.smartRow && suggestedApps.isNotEmpty()) {
                SuggestionRow(
                    entries = suggestedApps,
                    title = suggestionTitle,
                    onLaunch = onLaunch,
                    onLongPress = { entry ->
                        if (haptics) hapticsFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAppLongPress(entry)
                    },
                )
            }
            if (settings.smartRow && mostUsedApps.isNotEmpty()) {
                SuggestionRow(
                    entries = mostUsedApps,
                    title = mostUsedTitle,
                    onLaunch = onLaunch,
                    onLongPress = { entry ->
                        if (haptics) hapticsFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                        onAppLongPress(entry)
                    },
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (state.pinned.isEmpty()) {
                    EmptyHome(
                        isLoading = state.isLoading,
                        showDefaultButton = !state.isDefaultLauncher,
                        onOpenHomeSettings = onOpenHomeSettings,
                        modifier = Modifier.align(Alignment.Center),
                    )
                } else {
                    PinnedGrid(
                        pinned = state.pinned.take(settings.maxPinned),
                        dragOverlay = dragOverlay,
                        columns = settings.gridColumns,
                        iconSize = settings.iconSize.sizeDp.dp,
                        showLabels = settings.showLabels,
                        dockBounds = dockBounds,
                        onDockHover = { dockHoverSlot = it },
                        onLaunch = onLaunch,
                        onAppLongPress = onAppLongPress,
                        onReorder = onReorder,
                        onDropOnDock = onSetDockSlot,
                        onDropIntoFolder = onDropIntoFolder,
                        selectionMode = selectionMode,
                        selectedKeys = selectedKeys,
                        onToggleSelect = onToggleSelect,
                        onOpenGap = onOpenDrawer,
                        spacing = settings.gridSpacing.dp,
                        dockVertical = dockOnRight,
                        dockCount = state.dock.size,
                        haptics = haptics,
                        modifier = Modifier.align(
                            if (oneHanded) Alignment.BottomCenter else Alignment.TopCenter
                        ),
                    )
                }
            }
            if (dockOnRight && showDock) {
                DockColumn(
                    apps = state.dock,
                    iconSize = settings.iconSize.sizeDp.dp,
                    onBounds = { dockBounds = it },
                    onLaunch = onLaunch,
                    onAppLongPress = onAppLongPress,
                    haptics = haptics,
                )
            }
            }
            }

            SearchPill(onClick = onOpenSearch)
            Spacer(Modifier.height(14.dp))
            if (showDock && !dockOnRight) {
                Dock(
                    apps = state.dock,
                    dragOverlay = dragOverlay,
                    columns = settings.gridColumns,
                    iconSize = settings.iconSize.sizeDp.dp,
                    highlightSlot = dockHoverSlot,
                    onBounds = { dockBounds = it },
                    onLaunch = onLaunch,
                    onAppLongPress = onAppLongPress,
                    onReorderDock = onReorderDock,
                    dockMagnification = settings.dockMagnification,
                    reduceMotion = settings.reduceMotion,
                )
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}

/**
 * Pinned apps in a non-scrolling grid. Long-press picks a tile up; while it follows the
 * finger the other tiles rearrange live, and releasing over the dock drops it there.
 */
@Composable
private fun PinnedGrid(
    pinned: List<AppEntry>,
    dragOverlay: DragOverlayState,
    columns: Int,
    iconSize: Dp,
    showLabels: Boolean,
    dockBounds: Rect,
    onDockHover: (Int?) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onReorder: (List<AppEntry>) -> Unit,
    onDropOnDock: (Int, AppEntry) -> Unit,
    onDropIntoFolder: (String, AppEntry) -> Unit,
    selectionMode: Boolean,
    selectedKeys: Set<String>,
    onToggleSelect: (AppEntry) -> Unit,
    onOpenGap: () -> Unit,
    /** The room between the icons. */
    spacing: Dp = 0.dp,
    /** True when the dock stands on the right of the screen. */
    dockVertical: Boolean = false,
    /** How many apps are in the dock. */
    dockCount: Int = 0,
    /** The icons buzz when they are picked up. */
    haptics: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    val hapticsFeedback = LocalHapticFeedback.current
    val density = LocalDensity.current
    val rowSpacingPx = with(density) { (ROW_SPACING + spacing).toPx() }
    val dockExtraPx = with(density) { DOCK_DROP_EXTRA.toPx() }
    val iconSizePx = with(density) { iconSize.toPx() }

    var order by remember(pinned) { mutableStateOf(pinned) }
    var draggingKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var cellSize by remember { mutableStateOf(IntSize.Zero) }
    var hoverSlot by remember { mutableStateOf<Int?>(null) }
    var hoverFolderKey by remember { mutableStateOf<String?>(null) }
    var lastReflow by remember { mutableLongStateOf(0L) }
    // Where the folders sit on the screen, so a drag can find the one under the finger.
    val folderBounds = remember { mutableMapOf<String, Rect>() }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = GRID_TOP_PADDING)
            // The grid can be taller than the screen (landscape, large fonts), so it
            // scrolls instead of clipping the last row.
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(ROW_SPACING + spacing),
    ) {
        order.chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth()) {
                row.forEach { entry ->
                    key(entry.key) {
                    val isDragging = entry.key == draggingKey
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = spacing / 2)
                            .onGloballyPositioned {
                                if (cellSize == IntSize.Zero) cellSize = it.size
                                if (entry.isFolder) folderBounds[entry.key] = it.boundsInRoot()
                            }
                            .zIndex(if (isDragging) 1f else 0f),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (entry.isGap) {
                            // An empty cell the user left behind. Another icon can be
                            // dropped into it.
                            Box(
                                modifier = Modifier
                                    .size(iconSize)
                                    .clip(RoundedCornerShape(percent = 24))
                                    .border(
                                        width = 1.dp,
                                        color = palette.onWallpaperMuted,
                                        shape = RoundedCornerShape(percent = 24),
                                    )
                                    .clickable { onOpenGap() },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = palette.onWallpaperMuted,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        } else {
                        if (entry.key == hoverFolderKey) {
                            // The folder under the finger lights up, so it is clear
                            // where the icon will land.
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .padding(2.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(palette.pill)
                            )
                        }
                        DraggableAppTile(
                            entry = entry,
                            iconSize = iconSize,
                            showLabel = showLabels,
                            allowMove = true,
                            labelColor = palette.onWallpaper,
                            placeholderColor = palette.pill,
                            onClick = {
                                if (selectionMode) onToggleSelect(entry) else onLaunch(entry)
                            },
                            onLongPress = {
                                if (haptics) {
                                    hapticsFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                                onAppLongPress(entry)
                            },
                            onDragStart = { origin ->
                                draggingKey = entry.key
                                dragOffset = Offset.Zero
                                hoverSlot = null
                                lastReflow = 0L
                                onDockHover(null)
                                if (haptics) {
                                    hapticsFeedback.performHapticFeedback(
                                        HapticFeedbackType.TextHandleMove
                                    )
                                }
                                dragOverlay.entry = entry
                                dragOverlay.position =
                                    origin + Offset(iconSizePx / 2f, iconSizePx / 2f)
                            },
                            onDrag = { delta, rootPosition ->
                                // Read state inside the gesture: these lambdas outlive the
                                // composition that created them, so captured vals go stale.
                                if (draggingKey != entry.key) return@DraggableAppTile
                                dragOverlay.position = rootPosition

                                // Plain comparisons instead of allocating a Rect on every
                                // pointer event.
                                val overDock = dockBounds.width > 0f &&
                                    rootPosition.x >= dockBounds.left &&
                                    rootPosition.x <= dockBounds.right &&
                                    rootPosition.y >= dockBounds.top - dockExtraPx &&
                                    rootPosition.y <= dockBounds.bottom

                                if (overDock) {
                                    // A dock on the right is stacked, so the slot is
                                    // counted from top to bottom.
                                    val slot = if (dockVertical && dockCount > 0) {
                                        ((rootPosition.y - dockBounds.top) /
                                            (dockBounds.height / dockCount))
                                            .toInt()
                                            .coerceIn(0, dockCount - 1)
                                    } else {
                                        ((rootPosition.x - dockBounds.left) /
                                            (dockBounds.width / columns))
                                            .toInt()
                                            .coerceIn(0, columns - 1)
                                    }
                                    hoverSlot = slot
                                    onDockHover(slot)
                                    dragOffset += delta
                                    return@DraggableAppTile
                                }

                                if (hoverSlot != null) {
                                    hoverSlot = null
                                    onDockHover(null)
                                }

                                // A folder under the finger takes the app: the grid stops
                                // rearranging while the folder is highlighted instead.
                                val overFolder = if (entry.isFolder) {
                                    null
                                } else {
                                    folderBounds.entries.firstOrNull { (key, bounds) ->
                                        key != entry.key && bounds.contains(rootPosition)
                                    }?.key
                                }
                                if (overFolder != null) {
                                    if (hoverFolderKey != overFolder) hoverFolderKey = overFolder
                                    dragOffset += delta
                                    return@DraggableAppTile
                                }
                                if (hoverFolderKey != null) hoverFolderKey = null

                                val cellWidth = cellSize.width.toFloat()
                                val rowHeight = cellSize.height + rowSpacingPx
                                var offset = dragOffset + delta
                                val from = order.indexOfFirst { it.key == draggingKey }
                                if (from >= 0 && cellWidth > 0f && rowHeight > 0f) {
                                    val fromColumn = from % columns
                                    val fromRow = from / columns
                                    val fingerX = fromColumn * cellWidth + cellWidth / 2f + offset.x
                                    val fingerY = fromRow * rowHeight + rowHeight / 2f + offset.y
                                    val hoverColumn =
                                        (fingerX / cellWidth).toInt().coerceIn(0, columns - 1)
                                    val hoverRow = (fingerY / rowHeight).toInt().coerceAtLeast(0)
                                    val target = (hoverRow * columns + hoverColumn)
                                        .coerceIn(0, order.lastIndex)
                                    val now = SystemClock.uptimeMillis()
                                    if (target != from && now - lastReflow >= REFLOW_INTERVAL_MS) {
                                        lastReflow = now
                                        val columnShift = (target % columns) - fromColumn
                                        val rowShift = (target / columns) - fromRow
                                        order = order.toMutableList().apply {
                                            // Dropping an icon on an empty cell swaps
                                            // them, so the hole moves to where the icon
                                            // came from, the way it works on iOS.
                                            if (this[target].isGap) {
                                                val hole = this[target]
                                                this[target] = this[from]
                                                this[from] = hole
                                            } else {
                                                add(target, removeAt(from))
                                            }
                                        }
                                        // Keep the tile under the finger after its slot moves.
                                        offset -= Offset(
                                            columnShift * cellWidth,
                                            rowShift * rowHeight,
                                        )
                                    }
                                }
                                dragOffset = offset
                            },
                            onDragEnd = { moved ->
                                val key = draggingKey
                                val dropSlot = hoverSlot
                                val folderKey = hoverFolderKey
                                dragOverlay.entry = null
                                draggingKey = null
                                dragOffset = Offset.Zero
                                hoverSlot = null
                                hoverFolderKey = null
                                onDockHover(null)
                                when {
                                    folderKey != null && key != null -> {
                                        val entry = order.firstOrNull { it.key == key }
                                        // Dropped on a folder: the app moves inside it.
                                        order = pinned
                                        if (entry != null && !entry.isFolder) {
                                            onDropIntoFolder(folderKey, entry)
                                        }
                                    }
                                    dropSlot != null && key != null -> {
                                        val entry = order.firstOrNull { it.key == key }
                                        // Dropping on the dock is a copy: the grid order reverts.
                                        order = pinned
                                        if (entry != null) onDropOnDock(dropSlot, entry)
                                    }
                                    !moved -> {
                                        if (key != null) order.firstOrNull { it.key == key }
                                            ?.let(onAppLongPress)
                                    }
                                    else -> onReorder(order)
                                }
                            },
                            onDragAborted = {
                                dragOverlay.entry = null
                                dragOverlay.gridDragging = false
                                draggingKey = null
                                dragOffset = Offset.Zero
                                hoverSlot = null
                                hoverFolderKey = null
                                onDockHover(null)
                            },
                            modifier = if (isDragging) {
                                // The icon is drawn by the floating overlay; this slot
                                // stays empty so the grid shows where it will land.
                                Modifier.alpha(0f)
                            } else {
                                Modifier
                            },
                        )
                        }
                    }
                    }
                }
                repeat(columns - row.size) {
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EmptyHome(
    isLoading: Boolean,
    showDefaultButton: Boolean,
    onOpenHomeSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalPalette.current
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!isLoading) {
            Text(
                text = stringResource(R.string.empty_home),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onWallpaperMuted,
                textAlign = TextAlign.Center,
            )
        }
        if (showDefaultButton) {
            TextButton(onClick = onOpenHomeSettings) {
                Text(text = stringResource(R.string.set_default))
            }
        }
    }
}

@Composable
private fun SearchPill(onClick: () -> Unit) {
    val palette = LocalPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(palette.pill)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = stringResource(R.string.open_drawer),
            tint = palette.onWallpaperMuted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            text = stringResource(R.string.search_apps),
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onWallpaperMuted,
        )
    }
}

/**
 * The dock on the right of the screen, for left-handed use. The apps stand in a
 * column instead of a row.
 */
@Composable
private fun DockColumn(
    apps: List<AppEntry>,
    iconSize: Dp,
    onBounds: (Rect) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    haptics: Boolean,
) {
    val palette = LocalPalette.current
    val hapticsFeedback = LocalHapticFeedback.current
    Column(
        modifier = Modifier
            .width(86.dp)
            .systemBarsPadding()
            .padding(vertical = 12.dp, horizontal = 4.dp)
            .onGloballyPositioned { onBounds(it.boundsInRoot()) },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
    ) {
        apps.forEach { entry ->
            AppIconTile(
                entry = entry,
                onClick = { onLaunch(entry) },
                onLongClick = {
                    if (haptics) {
                        hapticsFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onAppLongPress(entry)
                },
                iconSize = iconSize,
                showLabel = false,
                placeholderColor = palette.pill,
            )
        }
    }
}

/**
 * The dock holds one app per grid column. Icons can be dragged sideways to reorder,
 * and a grid icon dropped on a slot replaces (or swaps with) what is there.
 */
@Composable
private fun Dock(
    apps: List<AppEntry>,
    dragOverlay: DragOverlayState,
    columns: Int,
    iconSize: Dp,
    highlightSlot: Int?,
    onBounds: (Rect) -> Unit,
    onLaunch: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    onReorderDock: (List<AppEntry>) -> Unit,
    /** Whether the icon under the finger grows. */
    dockMagnification: Boolean = true,
    /** Turns the movement off. */
    reduceMotion: Boolean = false,
) {
    val palette = LocalPalette.current
    var order by remember(apps) { mutableStateOf(apps) }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }
    var rowWidth by remember { mutableFloatStateOf(0f) }
    var lastReflow by remember { mutableLongStateOf(0L) }
    // Where the finger is in the dock, so the icon under it can grow.
    var pointerX by remember { mutableFloatStateOf(0f) }
    var touching by remember { mutableStateOf(false) }

    val count = order.size
    val cellWidth = if (count > 0) rowWidth / count else 0f
    val density = LocalDensity.current
    val iconSizePx = with(density) { iconSize.toPx() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned {
                rowWidth = it.size.width.toFloat()
                onBounds(it.boundsInRoot())
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    pointerX = down.position.x
                    touching = true
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        pointerX = change.position.x
                        if (!change.pressed) break
                    }
                    touching = false
                }
            },
    ) {
        order.forEachIndexed { slot, entry ->
            val isDragging = entry.key == dragKey
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (highlightSlot == slot) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .padding(2.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.pill)
                    )
                }
                DraggableAppTile(
                    entry = entry,
                    iconSize = iconSize,
                    showLabel = false,
                    placeholderColor = palette.pill,
                    onClick = { onLaunch(entry) },
                    onLongPress = { onAppLongPress(entry) },
                    onDragStart = { origin ->
                        dragKey = entry.key
                        dragOffset = Offset.Zero
                        lastReflow = 0L
                        dragOverlay.entry = entry
                        dragOverlay.position =
                            origin + Offset(iconSizePx / 2f, iconSizePx / 2f)
                    },
                    onDrag = { delta, rootPosition ->
                        if (dragKey != entry.key || cellWidth <= 0f) return@DraggableAppTile
                        dragOverlay.position = rootPosition
                        var offset = dragOffset + delta
                        val from = order.indexOfFirst { it.key == dragKey }
                        if (from >= 0) {
                            val center = from * cellWidth + cellWidth / 2f + offset.x
                            val target = (center / cellWidth).toInt().coerceIn(0, order.lastIndex)
                            val now = SystemClock.uptimeMillis()
                            if (target != from && now - lastReflow >= REFLOW_INTERVAL_MS) {
                                lastReflow = now
                                order = order.toMutableList().apply { add(target, removeAt(from)) }
                                offset -= Offset((target - from) * cellWidth, 0f)
                            }
                        }
                        dragOffset = offset
                    },
                    onDragEnd = { moved ->
                        val key = dragKey
                        dragOverlay.entry = null
                        dragKey = null
                        dragOffset = Offset.Zero
                        if (!moved) {
                            if (key != null) order.firstOrNull { it.key == key }
                                ?.let(onAppLongPress)
                        } else {
                            onReorderDock(order)
                        }
                    },
                    onDragAborted = { dragOverlay.entry = null },
                    modifier = (if (isDragging) {
                        Modifier.alpha(0f)
                    } else {
                        Modifier
                    }).graphicsLayer {
                        // iOS 16 dock: the icon under the finger grows and lifts.
                        if (cellWidth > 0f && !reduceMotion && dockMagnification) {
                            val center = slot * cellWidth + cellWidth / 2f
                            val distance = abs(center - pointerX)
                            val proximity = if (touching) {
                                (1f - (distance / (cellWidth * 1.7f)).coerceIn(0f, 1f))
                            } else {
                                0f
                            }
                            scaleX = 1f + 0.32f * proximity
                            scaleY = 1f + 0.32f * proximity
                            translationY = -8.dp.toPx() * proximity
                        }
                    },
                )
            }
        }
        // Keep the grid shape if the dock is short (should only happen transiently).
        repeat((columns - count).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
    }
}
