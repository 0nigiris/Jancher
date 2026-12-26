package io.jancher.launcher.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import io.jancher.launcher.designsystem.IosDark
import io.jancher.launcher.designsystem.IosType
import io.jancher.launcher.designsystem.springPress
import androidx.compose.ui.unit.dp
import io.jancher.launcher.model.UpdateError
import io.jancher.launcher.model.UpdateState

/**
 * Плашка обновления внизу экрана.
 *
 * Не диалог: модальное окно поверх домашнего экрана при каждом запуске
 * лаунчера — это ровно тот тип навязчивости, от которого мы уходим.
 * Плашка не мешает пользоваться лаунчером и уходит по «Позже».
 */
@Composable
fun UpdateBanner(
    state: UpdateState,
    onDownload: () -> Unit,
    onInstall: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val visible = state !is UpdateState.Idle && state !is UpdateState.Checking

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 300f)) { it } + fadeIn(),
        exit = slideOutVertically(tween(220)) { it } + fadeOut(tween(220)),
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .shadow(24.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xF21C1C1E))
                .border(0.5.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(26.dp))
                .padding(horizontal = 18.dp, vertical = 16.dp),
        ) {
            when (state) {
                is UpdateState.Available -> {
                    Text(
                        text = "Есть версия ${state.info.versionName}",
                        style = IosType.headline,
                        color = Color.White,
                    )
                    if (state.info.notes.isNotBlank()) {
                        Text(
                            text = state.info.notes,
                            style = IosType.subheadline,
                            color = IosDark.secondaryLabel,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Actions(
                        primary = "Обновить" + state.info.sizeBytes.asSizeSuffix(),
                        onPrimary = onDownload,
                        onSecondary = onDismiss,
                    )
                }

                is UpdateState.Downloading -> {
                    Text(
                        text = "Загрузка ${state.info.versionName}",
                        style = IosType.headline,
                        color = Color.White,
                    )
                    Box(
                        Modifier.padding(top = 14.dp).fillMaxWidth().height(4.dp)
                            .clip(RoundedCornerShape(50)).background(IosDark.fill),
                    ) {
                        Box(
                            Modifier.fillMaxWidth(state.progress.coerceIn(0f, 1f)).height(4.dp)
                                .clip(RoundedCornerShape(50)).background(IosDark.tint),
                        )
                    }
                }

                is UpdateState.ReadyToInstall -> {
                    Text(
                        text = "Версия ${state.info.versionName} готова",
                        style = IosType.headline,
                        color = Color.White,
                    )
                    Text(
                        text = "Система спросит подтверждение",
                        style = IosType.subheadline,
                        color = IosDark.secondaryLabel,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    Actions(primary = "Установить", onPrimary = onInstall, onSecondary = onDismiss)
                }

                is UpdateState.Failed -> {
                    Text(
                        text = when (state.reason) {
                            UpdateError.CHECKSUM -> "Файл скачался повреждённым"
                            UpdateError.INSTALL_FAILED -> "Установка не удалась"
                            UpdateError.BLOCKED -> "Установку запретила система (Auto Blocker)"
                            UpdateError.MALFORMED -> "Непонятный ответ сервера"
                            UpdateError.NETWORK -> "Не удалось скачать"
                        },
                        style = IosType.headline,
                        color = Color.White,
                    )
                    Actions(primary = "Повторить", onPrimary = onDownload, onSecondary = onDismiss)
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun Actions(
    primary: String,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Pill(primary, IosDark.tint, Modifier.weight(1f), onPrimary)
        Pill("Позже", IosDark.fill, Modifier.weight(1f), onSecondary)
    }
}

/** Кнопка-капсула: нажатие сжимает её пружиной, как в iOS. */
@Composable
private fun Pill(text: String, background: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .springPress(onClick = onClick)
            .clip(RoundedCornerShape(50))
            .background(background)
            .padding(vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = IosType.headline.copy(fontSize = 15.sp), color = Color.White, maxLines = 1)
    }
}

private fun Long.asSizeSuffix(): String =
    if (this <= 0) "" else " · ${this / 1024 / 1024} МБ"
