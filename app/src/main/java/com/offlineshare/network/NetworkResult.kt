package com.offlineshare.network

import com.offlineshare.utils.AppLog

/**
 * Typed network outcome for UI and logging.
 */
sealed class NetworkResult<out T> {
    data class Ok<T>(val value: T) : NetworkResult<T>()
    data class Err(
        val kind: Kind,
        val message: String,
        val cause: Throwable? = null
    ) : NetworkResult<Nothing>()

    enum class Kind {
        TIMEOUT,
        UNREACHABLE,
        UNAUTHORIZED,
        NOT_FOUND,
        CANCELLED,
        HTTP,
        IO,
        UNKNOWN
    }

    val isOk: Boolean get() = this is Ok
    fun getOrNull(): T? = (this as? Ok)?.value
}

object NetworkErrors {

    fun map(t: Throwable, log: Boolean = true): NetworkResult.Err {
        val msg = t.message.orEmpty()
        val kind = when {
            t is java.net.SocketTimeoutException ||
                t is java.io.InterruptedIOException ||
                msg.contains("timeout", true) ||
                msg.contains("timed out", true) ->
                NetworkResult.Kind.TIMEOUT
            t is java.net.ConnectException ||
                t is java.net.NoRouteToHostException ||
                t is java.net.UnknownHostException ||
                msg.contains("failed to connect", true) ||
                msg.contains("ECONNREFUSED", true) ||
                msg.contains("ENETUNREACH", true) ->
                NetworkResult.Kind.UNREACHABLE
            t is InterruptedException ||
                msg.contains("cancel", true) ||
                msg.contains("interrupted", true) ->
                NetworkResult.Kind.CANCELLED
            msg.contains("401") || msg.contains("403") ||
                msg.contains("unauthorized", true) ||
                msg.contains("forbidden", true) ->
                NetworkResult.Kind.UNAUTHORIZED
            msg.contains("404") || msg.contains("not found", true) ->
                NetworkResult.Kind.NOT_FOUND
            msg.startsWith("HTTP") || Regex("""\b5\d\d\b""").containsMatchIn(msg) ->
                NetworkResult.Kind.HTTP
            t is java.io.IOException ->
                NetworkResult.Kind.IO
            else ->
                NetworkResult.Kind.UNKNOWN
        }
        val human = human(kind, msg.ifBlank { t.javaClass.simpleName })
        if (log && kind != NetworkResult.Kind.CANCELLED) {
            AppLog.w(
                AppLog.Cat.NETWORK,
                "net ${kind.name}: $human | raw=${t.javaClass.simpleName}: $msg",
                t
            )
        }
        return NetworkResult.Err(kind, human, t)
    }

    fun human(kind: NetworkResult.Kind, detail: String = ""): String = when (kind) {
        NetworkResult.Kind.TIMEOUT -> "زمان اتصال تمام شد"
        NetworkResult.Kind.UNREACHABLE -> "دستگاه در دسترس نیست — وای‌فای/هات‌اسپات را بررسی کنید"
        NetworkResult.Kind.UNAUTHORIZED -> "کد یا PIN اشتباه است"
        NetworkResult.Kind.NOT_FOUND -> "فایل پیدا نشد"
        NetworkResult.Kind.CANCELLED -> "لغو شد"
        NetworkResult.Kind.HTTP -> "خطای سرور: $detail"
        NetworkResult.Kind.IO -> "خطای خواندن/نوشتن شبکه"
        NetworkResult.Kind.UNKNOWN -> detail.ifBlank { "خطای ناشناخته" }
    }

    /** One-line summary for log viewer / debug. */
    fun format(err: NetworkResult.Err): String =
        "[${err.kind}] ${err.message}" + (err.cause?.let { " (${it.javaClass.simpleName})" } ?: "")
}
