package io.jancher.launcher.updater

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import java.io.File

/**
 * Передаёт скачанный APK системному установщику.
 *
 * Система отвечает в широковещательный приёмник. Первый ответ почти всегда
 * STATUS_PENDING_USER_ACTION: внутри лежит окно подтверждения, и открыть его
 * должны мы сами. До 0.4.2 этот ответ никто не слушал, и кнопка «Установить»
 * ничего не делала.
 *
 * Подпись Android проверяет сам: APK с чужой подписью поверх нашей не встанет.
 */
class UpdateInstaller(
    private val context: Context,
    private val onFailed: (blocked: Boolean) -> Unit,
) {

    init {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        @Suppress("DEPRECATION")
                        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
                        ctx.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                    PackageInstaller.STATUS_SUCCESS -> Unit // процесс сейчас перезапустится
                    PackageInstaller.STATUS_FAILURE_ABORTED -> Unit // нажал «Отмена» сам
                    else -> onFailed(status == PackageInstaller.STATUS_FAILURE_BLOCKED)
                }
            }
        }
        context.registerReceiver(receiver, IntentFilter(ACTION_INSTALL_RESULT), Context.RECEIVER_NOT_EXPORTED)
    }

    fun install(apk: File): Boolean = runCatching {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            session.openWrite("jancher", 0, apk.length()).use { output ->
                apk.inputStream().use { it.copyTo(output) }
                session.fsync(output)
            }
            val intent = Intent(ACTION_INSTALL_RESULT).setPackage(context.packageName)
            val pending = PendingIntent.getBroadcast(
                context, sessionId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
            )
            session.commit(pending.intentSender)
        }
        true
    }.getOrDefault(false)

    companion object {
        const val ACTION_INSTALL_RESULT = "io.jancher.launcher.INSTALL_RESULT"
    }
}
