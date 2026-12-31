package com.github.uoxx3.volleyplus.extensions

import android.util.Log
import com.android.volley.AuthFailureError
import com.android.volley.NetworkError
import com.android.volley.NoConnectionError
import com.android.volley.ParseError
import com.android.volley.ServerError
import com.android.volley.TimeoutError
import com.android.volley.VolleyError
import com.github.uoxx3.volleyplus.request.RequestError
import com.github.uoxx3.volleyplus.utilities.DEBUG_VOLLEY_REQUEST
import java.nio.charset.StandardCharsets

/**
 * Converts this Volley error into a categorized [RequestError].
 *
 * A nonblank UTF-8 response body is preferred as the message, followed by the Volley error
 * message and localized message, with an English fallback when none is available.
 *
 * @receiver the Volley error to convert
 * @return the corresponding error category, message, and HTTP status code when available
 */
fun VolleyError.toRequestError(): RequestError {
    val networkResponse = this.networkResponse
    val responseMessage = networkResponse?.data
        ?.takeIf(ByteArray::isNotEmpty)
        ?.let { String(it, StandardCharsets.UTF_8) }
        ?.takeIf(String::isNotBlank)
    val realMessage = responseMessage ?: message ?: localizedMessage
    val statusCode = networkResponse?.statusCode

    Log.e(DEBUG_VOLLEY_REQUEST, this.localizedMessage ?: "", this)
    return when (this) {
        is ParseError                                          -> RequestError(
            message = realMessage ?: "Failed to deserialize the server response",
            type = RequestError.ErrorType.Serialization,
            statusCode = statusCode
        )

        is AuthFailureError, is ServerError                    -> RequestError(
            message = realMessage ?: "HTTP server error (${statusCode ?: "unknown"})",
            type = RequestError.ErrorType.Http,
            statusCode = statusCode
        )

        is NetworkError, is NoConnectionError, is TimeoutError -> RequestError(
            message = realMessage ?: "Network connection error",
            type = RequestError.ErrorType.Network,
            statusCode = statusCode
        )

        else                                                   -> {
            // Treat a present HTTP code (for example, 4xx or 5xx wrapped in a generic VolleyError) as Http.
            if (statusCode != null) {
                RequestError(
                    message = realMessage ?: "HTTP error $statusCode",
                    type = RequestError.ErrorType.Http,
                    statusCode = statusCode
                )
            } else {
                RequestError(
                    message = realMessage ?: "Unexpected network error",
                    type = RequestError.ErrorType.Network,
                    statusCode = null
                )
            }
        }
    }
}