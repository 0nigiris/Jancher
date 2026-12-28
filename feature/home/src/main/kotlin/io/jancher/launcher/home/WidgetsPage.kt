package io.jancher.launcher.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.jancher.launcher.data.WidgetConfig
import io.jancher.launcher.designsystem.IosRow
import io.jancher.launcher.designsystem.IosSection
import io.jancher.launcher.designsystem.IosSegmented
import io.jancher.launcher.designsystem.LocalIos
import io.jancher.launcher.platform.WidgetChoice
import kotlin.math.abs

private val HEIGHTS = listOf(100, 160, 240, 340)

/** Добавленные виджеты с высотой и порядком, ниже — все доступные по приложениям. */
@Composable
internal fun WidgetsPage(widgets: List<WidgetConfig>, actions: SettingsActions) {
    val ios = LocalIos.current
    val source = LocalWidgets.current
    val choices by produceState<List<WidgetChoice>>(emptyList()) { value = source.choices() }
    var openApp by remember { mutableStateOf<String?>(null) }

    LargeTitle(stringResource(R.string.widgets))
    widgets.forEachIndexed { i, widget ->
        val name = remember(widget.id) { source.label(widget.id) }
        IosSection(header = name ?: stringResource(R.string.widget_gone)) {
            if (name != null) {
                Box(Modifier.padding(12.dp)) {
                    IosSegmented(
                        options = listOf("S", "M", "L", "XL"),
                        selected = HEIGHTS.indices.minBy { abs(HEIGHTS[it] - widget.heightDp) },
                        onSelect = { actions.resizeWidget(widget.id, HEIGHTS[it]) },
                    )
                }
            }
            if (i > 0) {
                IosRow(stringResource(R.string.widget_up), titleColor = ios.tint) { actions.raiseWidget(widget.id) }
            }
            IosRow(stringResource(R.string.widget_remove), titleColor = ios.red, last = true) { actions.removeWidget(widget.id) }
        }
    }

    val byApp = remember(choices) { choices.groupBy { it.app } }
    IosSection(header = stringResource(R.string.widget_add), footer = stringResource(R.string.widget_note)) {
        byApp.entries.forEachIndexed { i, (app, list) ->
            val open = app == openApp
            IosRow(app, value = list.size.toString(), chevron = !open, last = !open && i == byApp.size - 1) {
                openApp = if (open) null else app
            }
            if (open) {
                list.forEachIndexed { j, choice ->
                    IosRow("    " + choice.label, titleColor = ios.tint, last = i == byApp.size - 1 && j == list.lastIndex) {
                        actions.addWidget(choice)
                    }
                }
            }
        }
    }
}
