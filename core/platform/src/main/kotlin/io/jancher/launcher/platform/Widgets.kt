package io.jancher.launcher.platform

import android.annotation.SuppressLint
import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Process
import android.util.SizeF
import android.view.MotionEvent
import android.view.ViewConfiguration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Виджет, который можно добавить: сам поставщик и подписи для списка. */
class WidgetChoice(val provider: AppWidgetProviderInfo, val app: String, val label: String)

/**
 * Системные виджеты. Номер виджета выдаёт система; лаунчер хранит только
 * номера и высоту, а содержимое рисует приложение-поставщик.
 */
class Widgets(private val context: Context) {

    private val manager: AppWidgetManager = AppWidgetManager.getInstance(context)

    /** Долгое нажатие на виджет: сам он его не обрабатывает. */
    var onLongPress: () -> Unit = {}

    private val host = object : AppWidgetHost(context, HOST_ID) {
        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?): AppWidgetHostView =
            LongPressHostView(context) { onLongPress() }
    }

    fun start() {
        // Система бросает исключение, если обновления виджетов не помещаются
        // в один ответ. Устаревшая картинка лучше упавшего лаунчера.
        runCatching { host.startListening() }
    }

    fun stop() {
        runCatching { host.stopListening() }
    }

    suspend fun choices(): List<WidgetChoice> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        manager.getInstalledProvidersForProfile(Process.myUserHandle()).mapNotNull { info ->
            runCatching {
                val app = pm.getApplicationInfo(info.provider.packageName, 0).loadLabel(pm).toString()
                WidgetChoice(info, app, info.loadLabel(pm))
            }.getOrNull()
        }.sortedWith(compareBy({ it.app.lowercase() }, { it.label.lowercase() }))
    }

    /** null — приложение виджета удалено. */
    fun info(id: Int): AppWidgetProviderInfo? = manager.getAppWidgetInfo(id)

    fun label(id: Int): String? = info(id)?.loadLabel(context.packageManager)

    fun allocate(): Int = host.allocateAppWidgetId()

    fun delete(id: Int) = host.deleteAppWidgetId(id)

    fun bind(id: Int, provider: AppWidgetProviderInfo): Boolean =
        manager.bindAppWidgetIdIfAllowed(id, provider.profile, provider.provider, null)

    /** Системный вопрос «разрешить лаунчеру добавлять виджеты?». */
    fun bindRequest(id: Int, provider: AppWidgetProviderInfo): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider.provider)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, provider.profile)

    fun needsSetup(id: Int): Boolean {
        val info = info(id) ?: return false
        val optional = info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        return info.configure != null && !optional
    }

    fun openSetup(activity: Activity, id: Int, requestCode: Int) =
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, null)

    fun defaultHeightDp(id: Int): Int {
        val density = context.resources.displayMetrics.density
        return ((info(id)?.minHeight ?: 0) / density).toInt().coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP)
    }

    /** @param activity контекст активити: тема и запуск окон из виджета берутся из него. */
    fun createView(activity: Context, id: Int): AppWidgetHostView? =
        info(id)?.let { host.createView(activity, id, it) }

    fun resize(view: AppWidgetHostView, widthDp: Float, heightDp: Float) =
        view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))

    /** Номера, о которых настройки не знают: остались от прерванного добавления. */
    fun forgetAllExcept(known: Set<Int>) = host.appWidgetIds.filter { it !in known }.forEach(::delete)

    companion object {
        private const val HOST_ID = 1024
        const val MIN_HEIGHT_DP = 80
        const val MAX_HEIGHT_DP = 420
    }
}

/** Касания уходят виджету, но удержание пальца на месте лаунчер забирает себе. */
@SuppressLint("ViewConstructor")
private class LongPressHostView(context: Context, private val onHold: () -> Unit) : AppWidgetHostView(context) {

    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var downX = 0f
    private var downY = 0f
    private var held = false
    private val hold = Runnable {
        held = true
        onHold()
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                held = false
                downX = event.x
                downY = event.y
                postDelayed(hold, ViewConfiguration.getLongPressTimeout().toLong())
            }
            MotionEvent.ACTION_MOVE ->
                if (abs(event.x - downX) > slop || abs(event.y - downY) > slop) removeCallbacks(hold)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> removeCallbacks(hold)
        }
        if (held) {
            // Виджет видит отмену, а не отпускание: иначе после удержания сработает ещё и нажатие.
            val cancel = MotionEvent.obtain(event).apply { action = MotionEvent.ACTION_CANCEL }
            super.dispatchTouchEvent(cancel)
            cancel.recycle()
            return true
        }
        super.dispatchTouchEvent(event)
        return true
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hold)
        super.onDetachedFromWindow()
    }
}
