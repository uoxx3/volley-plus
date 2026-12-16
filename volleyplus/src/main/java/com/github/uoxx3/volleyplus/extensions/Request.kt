package com.github.uoxx3.volleyplus.extensions

import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.Response
import com.github.uoxx3.volleyplus.client.VolleyPlusFactory
import com.github.uoxx3.volleyplus.request.RequestResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred

fun <T> Request<T>.applyRetryPolicy() =
    VolleyPlusFactory.applyRetryPolicy<T>(this)


suspend fun <T> RequestQueue.awaitRequest(
    requestFactory: (
        listener: Response.Listener<T>,
        errorListener: Response.ErrorListener
    ) -> Request<T>
): RequestResult<T> {
    val deferred = CompletableDeferred<RequestResult<T>>()

    val listener = Response.Listener<T> { data ->
        if (!deferred.isCompleted) {
            deferred.complete(RequestResult.Success(data))
        }
    }

    val errorListener = Response.ErrorListener { error ->
        if (!deferred.isCompleted) {
            deferred.complete(RequestResult.Failure(error.toRequestError()))
        }
    }

    val request = requestFactory(listener, errorListener)

    deferred.invokeOnCompletion { cause ->
        if (cause is CancellationException) {
            request.cancel()
        }
    }

    add(request)

    return try {
        deferred.await()
    } catch (e: CancellationException) {
        request.cancel()
        throw e
    }
}