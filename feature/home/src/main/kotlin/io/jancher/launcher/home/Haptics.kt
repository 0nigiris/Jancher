package io.jancher.launcher.home

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

/**
 * Вибрация через View: без разрешений и с учётом системной настройки.
 * Compose-овский TextHandleMove на Samsung почти не ощущается, поэтому
 * берутся константы, которые One UI отыгрывает чётким «тиком».
 */
class Haptics(private val view: View) {
    /** Переход на следующую букву. */
    fun tick() {
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK
            else HapticFeedbackConstants.CLOCK_TICK,
        )
    }

    /** Касание рельса, выбор приложения пальцем. */
    fun select() {
        view.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 34) HapticFeedbackConstants.SEGMENT_TICK
            else HapticFeedbackConstants.KEYBOARD_TAP,
        )
    }

    /** Запуск, открытие меню. */
    fun confirm() {
        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    }
}

@Composable
fun rememberHaptics(): Haptics {
    val view = LocalView.current
    return remember(view) { Haptics(view) }
}
