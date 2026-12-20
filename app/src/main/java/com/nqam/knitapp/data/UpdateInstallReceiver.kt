package com.nqam.knitapp.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object UpdateInstallBus {
    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    fun emit(message: String?) {
        _statusMessage.value = message
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val rawMsg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirmIntent) }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                UpdateInstallBus.emit("Обновление успешно установлено.")
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                UpdateInstallBus.emit("Установка обновления отменена пользователем.")
            }
            PackageInstaller.STATUS_FAILURE_CONFLICT -> {
                UpdateInstallBus.emit("Конфликт подписи APK: удалите старую тестовую сборку и установите релиз заново.")
            }
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> {
                UpdateInstallBus.emit("Пакет несовместим с версией Android на устройстве.")
            }
            PackageInstaller.STATUS_FAILURE_STORAGE -> {
                UpdateInstallBus.emit("Недостаточно памяти для установки обновления.")
            }
            PackageInstaller.STATUS_FAILURE_INVALID -> {
                UpdateInstallBus.emit("Загруженный APK поврежден или некорректен.")
            }
            else -> {
                UpdateInstallBus.emit("Не удалось установить обновление: ${rawMsg ?: "код $status"}")
            }
        }
    }
}
