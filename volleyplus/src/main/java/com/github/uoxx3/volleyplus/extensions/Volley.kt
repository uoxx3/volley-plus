package com.github.uoxx3.volleyplus.extensions

import com.android.volley.AuthFailureError
import com.android.volley.NetworkError
import com.android.volley.NoConnectionError
import com.android.volley.ParseError
import com.android.volley.ServerError
import com.android.volley.TimeoutError
import com.android.volley.VolleyError
import com.github.uoxx3.volleyplus.request.RequestError

internal fun VolleyError.toRequestError(): RequestError {
    val networkResponse = this.networkResponse
    val statusCode = networkResponse?.statusCode

    return when (this) {
        is ParseError                                          -> RequestError(
            message = message ?: "Error al deserializar la respuesta del servidor",
            type = RequestError.ErrorType.Serialization,
            statusCode = statusCode
        )

        is AuthFailureError, is ServerError                    -> RequestError(
            message = message ?: "Error HTTP del servidor (${statusCode ?: "desconocido"})",
            type = RequestError.ErrorType.Http,
            statusCode = statusCode
        )

        is NetworkError, is NoConnectionError, is TimeoutError -> RequestError(
            message = message ?: "Error de conexión de red",
            type = RequestError.ErrorType.Network,
            statusCode = statusCode
        )

        else                                                   -> {
            // Treat a present HTTP code (for example, 4xx or 5xx wrapped in a generic VolleyError) as Http.
            if (statusCode != null) {
                RequestError(
                    message = message ?: "Error HTTP $statusCode",
                    type = RequestError.ErrorType.Http,
                    statusCode = statusCode
                )
            } else {
                RequestError(
                    message = message ?: "Error de red inesperado",
                    type = RequestError.ErrorType.Network,
                    statusCode = null
                )
            }
        }
    }
}