package com.example.smartresidentialcomplex.data.remote

import android.content.Context
import retrofit2.HttpException
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Типізована модель мережевої помилки (Завдання 12 — просунутий рівень).
 * Розділяє помилки за причиною, HTTP-кодом, можливістю повторної спроби (isRetryable)
 * та формує зрозумілі повідомлення для користувача.
 */
sealed class NetworkFailure(
    val httpCode: Int?,
    val userTitle: String,
    val userMessage: String,
    val isRetryable: Boolean
) {
    class NoInternet : NetworkFailure(
        httpCode = null,
        userTitle = "Відсутнє підключення до інтернету",
        userMessage = "Перевірте Wi-Fi або мобільні дані. Завантажено останні збережені дані з кешу.",
        isRetryable = true
    )

    class Timeout : NetworkFailure(
        httpCode = 408,
        userTitle = "Перевищено час очікування (Timeout)",
        userMessage = "Сервер телеметрії відповідає занадто довго. Виконано автоматичні повторні спроби.",
        isRetryable = true
    )

    class Unauthorized : NetworkFailure(
        httpCode = 401,
        userTitle = "Помилка авторизації (HTTP 401)",
        userMessage = "Ваш JWT-токен недійсний або відсутній. Перезайдіть у систему або оновіть сесію.",
        isRetryable = false
    )

    class NotFound : NetworkFailure(
        httpCode = 404,
        userTitle = "Ресурс не знайдено (HTTP 404)",
        userMessage = "Запитуваний ендпоінт телеметрії ЖК не знайдено на сервері.",
        isRetryable = false
    )

    class ServerUnavailable(code: Int) : NetworkFailure(
        httpCode = code,
        userTitle = "Збій сервера телеметрії (HTTP $code)",
        userMessage = "Зовнішній сервіс тимчасово перевантажений. Спробуйте оновити дані пізніше.",
        isRetryable = true
    )

    class Unknown(details: String) : NetworkFailure(
        httpCode = null,
        userTitle = "Непередбачена помилка мережі",
        userMessage = details,
        isRetryable = false
    )
}

object NetworkErrorMapper {
    fun map(throwable: Throwable): NetworkFailure {
        return when (throwable) {
            is HttpException -> {
                when (val code = throwable.code()) {
                    401, 403 -> NetworkFailure.Unauthorized()
                    404 -> NetworkFailure.NotFound()
                    408, 429 -> NetworkFailure.Timeout()
                    in 500..599 -> NetworkFailure.ServerUnavailable(code)
                    else -> NetworkFailure.Unknown("HTTP помилка №$code: ${throwable.message()}")
                }
            }
            is SocketTimeoutException -> NetworkFailure.Timeout()
            is UnknownHostException -> NetworkFailure.NoInternet()
            is IOException -> {
                val msg = throwable.message.orEmpty()
                when {
                    msg.contains("503") || msg.contains("500") -> NetworkFailure.ServerUnavailable(503)
                    msg.contains("404") -> NetworkFailure.NotFound()
                    msg.contains("timeout", ignoreCase = true) -> NetworkFailure.Timeout()
                    else -> NetworkFailure.NoInternet()
                }
            }
            else -> NetworkFailure.Unknown(throwable.message ?: "Невідома помилка виконання запиту")
        }
    }
}

/**
 * Архітектурне рішення (Завдання 12 — Реєстрація помилок у локальний файл):
 * Усі перехоплені мережеві винятки записуються у файл `network_errors.log` у внутрішньому
 * сховищі застосунку (filesDir) із точним часом події, типом помилки та HTTP-статусом.
 */
object NetworkErrorFileLogger {
    private const val LOG_FILE_NAME = "network_errors.log"
    private var logFile: File? = null
    private val dateFormat = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.getDefault())

    fun init(context: Context) {
        logFile = File(context.applicationContext.filesDir, LOG_FILE_NAME)
    }

    fun logError(operation: String, failure: NetworkFailure, rawThrowable: Throwable) {
        val file = logFile ?: return
        val timestamp = dateFormat.format(Date())
        val codeLabel = failure.httpCode?.toString() ?: "NETWORK_IO"
        val entry = "[$timestamp] [$codeLabel] $operation -> ${failure.userTitle} (${rawThrowable.javaClass.simpleName}: ${rawThrowable.message})\n"
        runCatching {
            file.appendText(entry)
        }
    }

    fun readLogs(): List<String> {
        val file = logFile ?: return emptyList()
        if (!file.exists()) return emptyList()
        return runCatching {
            file.readLines().takeLast(20).reversed()
        }.getOrDefault(emptyList())
    }

    fun clearLogs() {
        runCatching {
            logFile?.writeText("")
        }
    }
}