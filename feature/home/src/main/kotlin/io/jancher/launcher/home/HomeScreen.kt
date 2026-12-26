package io.jancher.launcher.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.Color
import android.os.SystemClock
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.platform.LocalConfiguration
import io.jancher.launcher.designsystem.WallpaperType
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.ComposedGroup
import io.jancher.launcher.model.App
import io.jancher.launcher.model.UpdateState
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    searchState: SearchUiState,
    onToggleGroup: (Long) -> Unit,
    onExpandGroup: (Long?) -> Unit,
    onLongClickApp: (App) -> Unit,
    onOpenSearch: () -> Unit,
    onQueryChange: (String) -> Unit,
    onCloseSearch: () -> Unit,
    menuState: MenuUiState,
    onCloseMenu: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAppInfo: () -> Unit,
    updateState: UpdateState,
    onDownloadUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onDismissUpdate: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onTrueBlackChange: (Boolean) -> Unit,
    onRequestDefaultHome: () -> Unit,
    onCheckUpdates: () -> Unit,
    isDefaultHome: Boolean,
    versionName: String,
    updatesSupported: Boolean,
    editorActions: GroupEditorActions,
    onOpenGroups: () -> Unit,
    onSetMembership: (Long, io.jancher.launcher.model.ComponentKey, Boolean) -> Unit,
    onRenameApp: (io.jancher.launcher.model.ComponentKey, String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val favoritesLayout = state.allGroups
        .firstOrNull { it.group.role == io.jancher.launcher.model.GroupRole.FAVORITES }
        ?.group?.layout ?: io.jancher.launcher.model.GroupLayout.LIST_COMFORT
    var railPreview by remember { mutableStateOf<Int?>(null) }

    // Рельс: звезда (избранное), затем только непустые группы — «#» и буквы.
    val railGroups = remember(state.groups) {
        state.groups.filter { it.apps.isNotEmpty() && it.group.showOnRail }
    }
    fun groupAt(index: Int): ComposedGroup? = if (index == 0) null else railGroups.getOrNull(index - 1)

    // Пока палец на рельсе, показывается группа под пальцем; потом — открытая.
    val shown: ComposedGroup? = railPreview?.let { groupAt(it) }
        ?: if (railPreview == null) state.groups.firstOrNull { it.group.id == state.expandedGroupId } else null
    val dim by animateFloatAsState(if (shown != null) 0.38f else 0f, tween(260), label = "dim")
    val topGap = (LocalConfiguration.current.screenHeightDp * 0.17f).dp

    // Для лаунчера «назад» — это не выход, а возврат к исходному состоянию
    // главного экрана. Выходить некуда: это и есть корень системы.
    BackHandler(
        enabled = searchState.active || menuState.app != null ||
            state.settingsOpen || state.expandedGroupId != null,
    ) {
        when {
            state.editor != null -> Unit
            state.settingsOpen -> onCloseSettings()
            menuState.app != null -> onCloseMenu()
            searchState.active -> onCloseSearch()
            else -> onExpandGroup(null)
        }
    }

    Box(
        modifier
            .fillMaxSize()
            .swipeUpFromBottom(enabled = !searchState.active, onTriggered = onOpenSearch)
            // Долгое нажатие по пустому месту — вход в настройки. Модификатор
            // стоит на контейнере под списком, поэтому строки приложений
            // забирают своё долгое нажатие раньше и меню не конфликтует.
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { if (state.expandedGroupId != null) onExpandGroup(null) },
                    onLongPress = { onOpenSettings() },
                )
            },
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))

        AnimatedContent(
            targetState = shown,
            contentKey = { it?.group?.id },
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(spring(dampingRatio = 0.85f, stiffness = 420f), initialScale = 0.97f))
                    .togetherWith(fadeOut(tween(110)) + scaleOut(tween(110), targetScale = 1.02f))
            },
            label = "home",
        ) { group ->
            val bornAt = remember { SystemClock.uptimeMillis() }
            LazyColumn(
                modifier = Modifier.fillMaxSize().systemBarsPadding(),
                contentPadding = PaddingValues(start = 24.dp, end = 72.dp, top = topGap, bottom = 48.dp),
            ) {
                if (group == null) {
                    item(key = "clock") { Clock(Modifier.padding(bottom = 28.dp).staggerIn(0, bornAt)) }
                    itemsIndexed(state.favorites.chunked(favoritesLayout.columns()), key = { _, r -> "f-" + r.first().key.asString() }) { i, row ->
                        Box(Modifier.staggerIn(i + 1, bornAt)) { AppLine(row, favoritesLayout, onLongClickApp) }
                    }
                } else {
                    item(key = "title") {
                        Text(
                            text = group.group.title,
                            style = WallpaperType.letter,
                            modifier = Modifier.padding(bottom = 16.dp).staggerIn(0, bornAt),
                        )
                    }
                    itemsIndexed(group.apps.chunked(group.group.layout.columns()), key = { _, r -> "a-" + r.first().key.asString() }) { i, row ->
                        Box(Modifier.staggerIn(i + 1, bornAt)) { AppLine(row, group.group.layout, onLongClickApp) }
                    }
                }
            }
        }

        GroupRail(
            labels = listOf("☆") + railGroups.map { it.group.title },
            onPreview = { railPreview = it },
            onCommit = { index -> onExpandGroup(groupAt(index)?.group?.id) },
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .systemBarsPadding()
                .padding(top = topGap / 2, end = RAIL_EDGE_INSET),
        )

        if (state.settingsOpen) {
            SettingsOverlay(
                trueBlack = state.settings.trueBlack,
                isDefaultHome = isDefaultHome,
                versionName = versionName,
                updatesSupported = updatesSupported,
                onTrueBlackChange = onTrueBlackChange,
                onRequestDefaultHome = onRequestDefaultHome,
                onCheckUpdates = onCheckUpdates,
                onOpenGroups = onOpenGroups,
                onDismiss = onCloseSettings,
            )
        }

        state.editor?.let { route ->
            GroupEditor(
                groups = state.allGroups,
                allApps = state.allApps,
                openGroupId = route.takeIf { it != EDITOR_LIST },
                actions = editorActions,
            )
        }

        menuState.app?.let { app ->
            AppMenu(
                app = app,
                isFavorite = menuState.isFavorite,
                groups = menuState.groups,
                onSetMembership = { id, include -> onSetMembership(id, app.key, include) },
                onRename = { onRenameApp(app.key, it) },
                onToggleFavorite = onToggleFavorite,
                onOpenAppInfo = onOpenAppInfo,
                onDismiss = onCloseMenu,
            )
        }

        UpdateBanner(
            state = updateState,
            onDownload = onDownloadUpdate,
            onInstall = onInstallUpdate,
            onDismiss = onDismissUpdate,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .systemBarsPadding(),
        )

        if (searchState.active) {
            SearchOverlay(
                state = searchState,
                onQueryChange = onQueryChange,
                onDismiss = onCloseSearch,
                onLongClickApp = onLongClickApp,
            )
        }

    }
}

/**
 * Рельс отодвинут от края: последние ~20dp экрана принадлежат системному
 * жесту «назад», и попытка их отобрать ломает навигацию всей системы.
 */
private val RAIL_EDGE_INSET = 20.dp
