package com.cleanlauncher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cleanlauncher.R
import com.cleanlauncher.data.AppShortcut
import com.cleanlauncher.data.FuzzyMatch
import com.cleanlauncher.data.LibraryCategories
import com.cleanlauncher.model.AppEntry
import com.cleanlauncher.ui.components.AppIconTile
import kotlinx.coroutines.launch

/** One button that slides out of an app in the app library. */
private data class LibraryAction(val label: String, val onClick: () -> Unit)

/** One row of the app library: a heading or an app. */
private sealed interface DrawerRow {
    data class Heading(val title: String) : DrawerRow
    data class App(val entry: AppEntry) : DrawerRow
    data object Recents : DrawerRow
}

@Composable
fun AppDrawer(
    apps: List<AppEntry>,
    pinnedKeys: Set<String>,
    hiddenKeys: Set<String>,
    gridColumns: Int,
    iconSize: Dp,
    showLabels: Boolean,
    /** The apps that were opened last, the newest first. */
    recentKeys: List<String> = emptyList(),
    /** The group every app belongs to. */
    categories: Map<String, String> = emptyMap(),
    /** The quick actions of every app that was opened. */
    shortcuts: Map<String, List<AppShortcut>> = emptyMap(),
    onLaunch: (AppEntry) -> Unit,
    onAppLongPress: (AppEntry) -> Unit,
    /** Reads the quick actions of an app. */
    onLoadShortcuts: (String) -> Unit = {},
    /** Starts one of the quick actions. */
    onLaunchShortcut: (AppShortcut) -> Unit = {},
    /** Takes the app off the home screen. */
    onRemoveFromHome: (AppEntry) -> Unit = {},
    /** Hides the app from the launcher. */
    onToggleHidden: (AppEntry) -> Unit = {},
    onClose: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val visible = remember(apps, hiddenKeys) { apps.filterNot { it.key in hiddenKeys } }
    val recent = remember(apps, recentKeys) {
        recentKeys.mapNotNull { key -> apps.firstOrNull { it.key == key } }
    }
    // A few letters are enough: "gm" finds Gmail.
    val matched = remember(visible, query) {
        if (query.isBlank()) {
            visible
        } else {
            FuzzyMatch.search(query, visible) { it.label }
        }
    }
    val gridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    // The rows of the library: the recent apps, then a heading per group.
    val rows = remember(matched, categories, query, recent) {
        val built = mutableListOf<DrawerRow>()
        if (query.isBlank() && recent.isNotEmpty()) built.add(DrawerRow.Recents)
        if (query.isBlank()) {
            LibraryCategories.order.forEach { category ->
                val members = matched.filter { categories[it.packageName] == category }
                if (members.isNotEmpty()) {
                    built.add(DrawerRow.Heading(category))
                    members.forEach { built.add(DrawerRow.App(it)) }
                }
            }
        } else {
            matched.forEach { built.add(DrawerRow.App(it)) }
        }
        built
    }
    // The letters of the rail, and the row each of them jumps to.
    val letterRows = remember(rows) {
        val map = LinkedHashMap<String, Int>()
        rows.forEachIndexed { index, row ->
            if (row is DrawerRow.App) {
                val letter = row.entry.label.trim().firstOrNull { it.isLetter() }
                    ?.uppercase()
                    ?.toString()
                    ?: "#"
                if (!map.containsKey(letter)) map[letter] = index
            }
        }
        map
    }

    val removeHomeLabel = stringResource(R.string.action_remove_home)
    val hideLabel = stringResource(R.string.action_hide)
    val moreLabel = stringResource(R.string.action_more)

    Box(
        modifier = Modifier
            .fillMaxSize()
            // Fully opaque: no per-frame blending with the home screen behind it.
            .background(MaterialTheme.colorScheme.background)
            .systemBarsPadding()
            .padding(horizontal = 20.dp),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Spacer(Modifier.height(12.dp))
            SearchField(query = query, onQueryChange = { query = it }, onClose = onClose)
            Spacer(Modifier.height(16.dp))

            if (matched.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.drawer_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(gridColumns),
                    state = gridState,
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 32.dp),
                ) {
                    rows.forEach { row ->
                        when (row) {
                            is DrawerRow.Recents -> item(span = { GridItemSpan(maxLineSpan) }) {
                                Column {
                                    Text(
                                        text = stringResource(R.string.library_recents),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(vertical = 4.dp),
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                        recent.take(10).forEach { entry ->
                                            AppIconTile(
                                                entry = entry,
                                                onClick = { onLaunch(entry) },
                                                onLongClick = { onAppLongPress(entry) },
                                                iconSize = iconSize,
                                                showLabel = false,
                                            )
                                        }
                                    }
                                }
                            }

                            is DrawerRow.Heading -> item(span = { GridItemSpan(maxLineSpan) }) {
                                Text(
                                    text = row.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            }

                            is DrawerRow.App -> item(key = row.entry.key) {
                                LibraryTile(
                                    entry = row.entry,
                                    iconSize = iconSize,
                                    showLabels = showLabels,
                                    upActions = shortcuts[row.entry.packageName].orEmpty()
                                        .map { shortcut ->
                                            LibraryAction(shortcut.longLabel.ifBlank { shortcut.label }) {
                                                onLaunchShortcut(shortcut)
                                            }
                                        },
                                    downActions = listOfNotNull(
                                        if (row.entry.key in pinnedKeys) {
                                            LibraryAction(removeHomeLabel) {
                                                onRemoveFromHome(row.entry)
                                            }
                                        } else {
                                            null
                                        },
                                        if (row.entry.key !in hiddenKeys) {
                                            LibraryAction(hideLabel) { onToggleHidden(row.entry) }
                                        } else {
                                            null
                                        },
                                    ),
                                    moreLabel = moreLabel,
                                    onRequestShortcuts = { onLoadShortcuts(row.entry.packageName) },
                                    onMore = { onAppLongPress(row.entry) },
                                    onLaunch = { onLaunch(row.entry) },
                                    onLongPress = { onAppLongPress(row.entry) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // The rail of letters on the right: tap one to jump to the first app that
        // starts with it.
        if (letterRows.size > 1) {
            ScrubberRail(
                letters = letterRows.keys.toList(),
                onPick = { letter ->
                    letterRows[letter]?.let { index ->
                        scope.launch { gridState.scrollToItem(index) }
                    }
                },
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 2.dp),
            )
        }
    }
}

/**
 * An app in the app library. Swiping it up shows its quick actions, swiping it down
 * shows what can be done to the app itself, the way iOS does it.
 */
@Composable
private fun LibraryTile(
    entry: AppEntry,
    iconSize: Dp,
    showLabels: Boolean,
    upActions: List<LibraryAction>,
    downActions: List<LibraryAction>,
    moreLabel: String,
    onRequestShortcuts: () -> Unit,
    onMore: () -> Unit,
    onLaunch: () -> Unit,
    onLongPress: () -> Unit,
) {
    // 1 = the quick actions are open, -1 = the app actions are open.
    var open by remember(entry.key) { mutableStateOf(0) }
    var drag by remember(entry.key) { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val threshold = with(density) { 26.dp.toPx() }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(entry.key) {
                detectVerticalDragGestures(
                    onDragStart = { drag = 0f },
                    onVerticalDrag = { change, amount ->
                        drag += amount
                        change.consume()
                    },
                    onDragEnd = {
                        val moved = drag
                        drag = 0f
                        open = when {
                            moved <= -threshold -> 1
                            moved >= threshold -> -1
                            else -> 0
                        }
                        if (open == 1) onRequestShortcuts()
                    },
                    onDragCancel = { drag = 0f },
                )
            },
    ) {
        Box(
            modifier = Modifier.graphicsLayer {
                // The icon steps aside a little so the buttons have room.
                translationY = if (open == 0) 0f else -6.dp.toPx()
            }
        ) {
            AppIconTile(
                entry = entry,
                onClick = onLaunch,
                onLongClick = onLongPress,
                iconSize = iconSize,
                showLabel = showLabels,
            )
        }

        val actions = when (open) {
            1 -> upActions + LibraryAction(moreLabel, onMore)
            -1 -> downActions
            else -> emptyList()
        }
        AnimatedVisibility(visible = actions.isNotEmpty()) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                actions.forEach { action ->
                    Text(
                        text = action.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .padding(bottom = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                open = 0
                                action.onClick()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)),
        placeholder = { Text(stringResource(R.string.search_apps)) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.clear_search),
                    )
                }
            } else {
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = stringResource(R.string.close_drawer),
                    )
                }
            }
        },
        singleLine = true,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = colors.surfaceVariant,
            unfocusedContainerColor = colors.surfaceVariant,
            disabledContainerColor = colors.surfaceVariant,
            focusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            unfocusedIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            disabledIndicatorColor = androidx.compose.ui.graphics.Color.Transparent,
            cursorColor = colors.primary,
            focusedTextColor = colors.onSurface,
            unfocusedTextColor = colors.onSurface,
            focusedPlaceholderColor = colors.onSurfaceVariant,
            unfocusedPlaceholderColor = colors.onSurfaceVariant,
            focusedLeadingIconColor = colors.onSurfaceVariant,
            unfocusedLeadingIconColor = colors.onSurfaceVariant,
            focusedTrailingIconColor = colors.onSurfaceVariant,
            unfocusedTrailingIconColor = colors.onSurfaceVariant,
        ),
    )
}
