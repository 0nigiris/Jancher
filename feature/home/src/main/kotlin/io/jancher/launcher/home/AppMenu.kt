package io.jancher.launcher.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.ComposedGroup
import io.jancher.launcher.designsystem.IosCheck
import io.jancher.launcher.designsystem.IosMotion
import io.jancher.launcher.designsystem.IosRow
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.designsystem.iosPress
import io.jancher.launcher.model.App
import io.jancher.launcher.platform.Shortcut

private enum class MenuPage { MAIN, GROUPS, RENAME }

/**
 * Меню приложения по долгому нажатию, в манере контекстного меню iOS:
 * карточка приложения сверху, под ней список действий. Появляется пружиной
 * из-под пальца, а не выезжает снизу.
 */
@Composable
fun AppMenu(
    app: App,
    isFavorite: Boolean,
    groups: List<ComposedGroup>,
    onSetMembership: (Long, Boolean) -> Unit,
    onRename: (String?) -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ios = LocalIos.current
    val shortcutSource = LocalShortcutSource.current
    var shortcuts by remember(app.key) { mutableStateOf<List<Shortcut>>(emptyList()) }
    var page by remember(app.key) { mutableStateOf(MenuPage.MAIN) }
    var shown by remember { mutableStateOf(false) }
    val appear by animateFloatAsState(if (shown) 1f else 0f, IosMotion.bouncy(), label = "menu")

    LaunchedEffect(app.key) {
        shown = true
        shortcuts = shortcutSource.load(app.key)
    }

    Box(
        modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f * appear.coerceIn(0f, 1f)))
            .iosPress(onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .systemBarsPadding()
                .padding(horizontal = 40.dp)
                .graphicsLayer {
                    val s = 0.85f + 0.15f * appear
                    scaleX = s; scaleY = s; alpha = appear.coerceIn(0f, 1f)
                }
                .iosPress(onClick = {}),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(ios.material)
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppIcon(key = app.key, size = 52.dp)
                Column(Modifier.padding(start = 12.dp)) {
                    Text(app.displayLabel, style = IosType.headline, color = ios.label, maxLines = 1)
                    if (app.customLabel != null) {
                        Text(app.label, style = IosType.footnote, color = ios.secondaryLabel, maxLines = 1)
                    }
                }
            }

            Box(Modifier.padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(ios.cell)) {
                AnimatedContent(targetState = page, label = "page") { current ->
                    Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                        when (current) {
                            MenuPage.MAIN -> {
                                shortcuts.forEach { shortcut ->
                                    IosRow(shortcut.label) {
                                        shortcutSource.start(shortcut, app.key, null)
                                        onDismiss()
                                    }
                                }
                                IosRow(if (isFavorite) "Убрать из избранного" else "В избранное") {
                                    onToggleFavorite()
                                    onDismiss()
                                }
                                IosRow("Группы", chevron = true) { page = MenuPage.GROUPS }
                                IosRow("Переименовать") { page = MenuPage.RENAME }
                                IosRow("О приложении", last = true) {
                                    onOpenAppInfo()
                                    onDismiss()
                                }
                            }

                            MenuPage.GROUPS -> {
                                IosRow("‹ Назад", titleColor = ios.tint) { page = MenuPage.MAIN }
                                groups.forEachIndexed { i, composed ->
                                    val inside = composed.apps.any { it.key == app.key }
                                    IosRow(
                                        composed.group.title,
                                        last = i == groups.lastIndex,
                                        trailing = { IosCheck(inside) },
                                    ) { onSetMembership(composed.group.id, !inside) }
                                }
                            }

                            MenuPage.RENAME -> {
                                IosTextField(
                                    initial = app.displayLabel,
                                    key = "rename-${app.key}",
                                    placeholder = app.label,
                                    onCommit = {
                                        onRename(it)
                                        onDismiss()
                                    },
                                )
                                if (app.customLabel != null) {
                                    IosRow("Вернуть «${app.label}»", titleColor = ios.tint, last = true) {
                                        onRename(null)
                                        onDismiss()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
