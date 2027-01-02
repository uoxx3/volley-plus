package com.github.uoxx3.volleyplus.client

import android.content.Context
import android.util.Log
import com.android.volley.DefaultRetryPolicy
import com.android.volley.Request
import com.android.volley.RequestQueue
import com.android.volley.RetryPolicy
import com.android.volley.toolbox.HttpHeaderParser
import com.android.volley.toolbox.StringRequest
import com.github.uoxx3.volleyplus.extensions.toRequestError
import com.github.uoxx3.volleyplus.listener.UploadProgressListener
import com.github.uoxx3.volleyplus.request.RequestError
import com.github.uoxx3.volleyplus.request.RequestResult
import com.github.uoxx3.volleyplus.request.StreamPart
import com.github.uoxx3.volleyplus.request.StreamingMultipartRequest
import com.github.uoxx3.volleyplus.utilities.DEBUG_VOLLEY_CLIENT
import com.github.uoxx3.volleyplus.utilities.DEBUG_VOLLEY_REQUEST
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import java.nio.charset.Charset
import java.nio.charset.StandardCharsets
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds

/**
 * A typed Volley client for JSON and streaming multipart API requests.
 *
 * <p>Endpoints are resolved relative to [baseUrl]. Authentication uses the value returned by
 * [authorizationHeaderProvider] when available, otherwise it builds a Bearer header from
 * [accessTokenProvider].</p>
 *
 * @param context context used to create the Volley request queue
 * @param baseUrl absolute base URL for the API
 * @param accessTokenProvider supplies a token for the Bearer authorization header
 * @param authorizationHeaderProvider supplies a complete Authorization header, if available
 * @param json serializer configuration used to encode and decode JSON
 * @param commonMultipartPolicy shared default retry policy for multipart requests (60-second timeout, no retries)
 * @param commonPolicy shared default retry policy for non-multipart requests (Volley defaults)
 */
class VolleyPlusClient(
    context: Context,
    baseUrl: String,
    private val accessTokenProvider: () -> String? = { null },
    private val authorizationHeaderProvider: () -> String? = { null },
    private val json: Json = Json { ignoreUnknownKeys = true },
    private val commonMultipartPolicy: RetryPolicy = DefaultRetryPolicy(
        60.seconds.inWholeMilliseconds.toInt(),
        0,
        DefaultRetryPolicy.DEFAULT_BACKOFF_MULT,
    ),
    private val commonPolicy: RetryPolicy = DefaultRetryPolicy()
) {
    private val requestQueue: RequestQueue = VolleyPlusFactory.newRequestQueue(context)
    private val normalizedBaseUrl: String = normalizeBaseUrl(baseUrl)

    /* -------------------------------------------------
     * Operations without body GET/DELETE
     * ------------------------------------------------- */

    /**
     * Sends a GET request and decodes its response.
     *
     * @param endpoint relative API endpoint
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <T> get(
        endpoint: String,
        responseSerializer: DeserializationStrategy<T>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<T>) -> Unit,
    ): Request<*> = executeStringRequest(
        method = Request.Method.GET,
        endpoint = endpoint,
        body = null,
        contentType = null,
        responseSerializer = responseSerializer,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback,
    )

    /**
     * Sends a DELETE request and decodes its response.
     *
     * @param endpoint relative API endpoint
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <T> delete(
        endpoint: String,
        responseSerializer: DeserializationStrategy<T>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<T>) -> Unit,
    ): Request<*> = executeStringRequest(
        method = Request.Method.DELETE,
        endpoint = endpoint,
        body = null,
        contentType = null,
        responseSerializer = responseSerializer,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /* -------------------------------------------------
     * Operations with JSON serialization POST/PUT/PATCH
     * ------------------------------------------------- */

    /**
     * Encodes a request body as JSON, sends a POST request, and decodes the response.
     *
     * @param endpoint relative API endpoint
     * @param body request body to encode
     * @param bodySerializer serializer for [body]
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <Body, Response> postJson(
        endpoint: String,
        body: Body,
        bodySerializer: SerializationStrategy<Body>,
        responseSerializer: DeserializationStrategy<Response>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit,
    ): Request<*> = executeStringRequest(
        method = Request.Method.POST,
        endpoint = endpoint,
        body = json.encodeToString(bodySerializer, body),
        contentType = "application/json; charset=utf-8",
        responseSerializer = responseSerializer,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /**
     * Encodes a request body as JSON, sends a PUT request, and decodes the response.
     *
     * @param endpoint relative API endpoint
     * @param body request body to encode
     * @param bodySerializer serializer for [body]
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <Body, Response> putJson(
        endpoint: String,
        body: Body,
        bodySerializer: SerializationStrategy<Body>,
        responseSerializer: DeserializationStrategy<Response>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit,
    ): Request<*> = executeStringRequest(
        method = Request.Method.PUT,
        endpoint = endpoint,
        body = json.encodeToString(bodySerializer, body),
        contentType = "application/json; charset=utf-8",
        responseSerializer = responseSerializer,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /**
     * Encodes a request body as JSON, sends a PATCH request, and decodes the response.
     *
     * @param endpoint relative API endpoint
     * @param body request body to encode
     * @param bodySerializer serializer for [body]
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <Body, Response> patchJson(
        endpoint: String,
        body: Body,
        bodySerializer: SerializationStrategy<Body>,
        responseSerializer: DeserializationStrategy<Response>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit
    ): Request<*> = executeStringRequest(
        method = Request.Method.PATCH,
        endpoint = endpoint,
        body = json.encodeToString(bodySerializer, body),
        contentType = "application/json; charset=utf-8",
        responseSerializer = responseSerializer,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /* -------------------------------------------------
     * Operations multipart Text/Files/Streams
     * ------------------------------------------------- */

    /**
     * Sends a multipart POST request and decodes the response.
     *
     * @param endpoint relative API endpoint
     * @param textParams text fields to include
     * @param attachments file parts to include
     * @param responseSerializer serializer for the response body
     * @param progressListener optional upload progress listener
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <Response> postMultipart(
        endpoint: String,
        textParams: Map<String, String> = emptyMap(),
        attachments: Map<String, StreamPart> = emptyMap(),
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener? = null,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit,
    ): Request<*> = executeMultipart(
        method = Request.Method.POST,
        endpoint = endpoint,
        textParams = textParams,
        attachments = attachments,
        responseSerializer = responseSerializer,
        progressListener = progressListener,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /**
     * Sends a multipart PUT request and decodes the response.
     *
     * @param endpoint relative API endpoint
     * @param textParams text fields to include
     * @param attachments file parts to include
     * @param responseSerializer serializer for the response body
     * @param progressListener optional upload progress listener
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <Response> putMultipart(
        endpoint: String,
        textParams: Map<String, String> = emptyMap(),
        attachments: Map<String, StreamPart> = emptyMap(),
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener? = null,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit,
    ): Request<*> = executeMultipart(
        method = Request.Method.PUT,
        endpoint = endpoint,
        textParams = textParams,
        attachments = attachments,
        responseSerializer = responseSerializer,
        progressListener = progressListener,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /**
     * Sends a multipart PATCH request and decodes the response.
     *
     * @param endpoint relative API endpoint
     * @param textParams text fields to include
     * @param attachments file parts to include
     * @param responseSerializer serializer for the response body
     * @param progressListener optional upload progress listener
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @param callback receives the decoded result or a request failure
     * @return the queued Volley request
     */
    fun <Response> patchMultipart(
        endpoint: String,
        textParams: Map<String, String> = emptyMap(),
        attachments: Map<String, StreamPart> = emptyMap(),
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener? = null,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit,
    ): Request<*> = executeMultipart(
        method = Request.Method.PATCH,
        endpoint = endpoint,
        textParams = textParams,
        attachments = attachments,
        responseSerializer = responseSerializer,
        progressListener = progressListener,
        tag = tag,
        headers = headers,
        retryPolicy = retryPolicy,
        callback = callback
    )

    /* -------------------------------------------------
     * Suspend operations (all of the above)
     * ------------------------------------------------- */

    /**
     * Suspends until a GET request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <T> getAwait(
        endpoint: String,
        responseSerializer: DeserializationStrategy<T>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<T> = awaitRequest { callback ->
        get(
            endpoint = endpoint,
            responseSerializer = responseSerializer,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy, callback = callback
        )
    }

    /**
     * Suspends until a DELETE request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <T> deleteAwait(
        endpoint: String,
        responseSerializer: DeserializationStrategy<T>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null,
    ): RequestResult<T> = awaitRequest { callback ->
        delete(
            endpoint = endpoint,
            responseSerializer = responseSerializer,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback
        )
    }

    /**
     * Suspends until a JSON POST request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param body request body to encode
     * @param bodySerializer serializer for [body]
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <Body, Response> postJsonAwait(
        endpoint: String,
        body: Body,
        bodySerializer: SerializationStrategy<Body>,
        responseSerializer: DeserializationStrategy<Response>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<Response> = awaitRequest { callback ->
        postJson(
            endpoint = endpoint,
            body = body,
            bodySerializer = bodySerializer,
            responseSerializer = responseSerializer,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback
        )
    }

    /**
     * Suspends until a JSON PUT request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param body request body to encode
     * @param bodySerializer serializer for [body]
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <Body, Response> putJsonAwait(
        endpoint: String,
        body: Body,
        bodySerializer: SerializationStrategy<Body>,
        responseSerializer: DeserializationStrategy<Response>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<Response> = awaitRequest { callback ->
        putJson(
            endpoint = endpoint,
            body = body,
            bodySerializer = bodySerializer,
            responseSerializer = responseSerializer,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback
        )
    }

    /**
     * Suspends until a JSON PATCH request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param body request body to encode
     * @param bodySerializer serializer for [body]
     * @param responseSerializer serializer for the response body
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <Body, Response> patchJsonAwait(
        endpoint: String,
        body: Body,
        bodySerializer: SerializationStrategy<Body>,
        responseSerializer: DeserializationStrategy<Response>,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<Response> = awaitRequest { callback ->
        patchJson(
            endpoint = endpoint,
            body = body,
            bodySerializer = bodySerializer,
            responseSerializer = responseSerializer,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback
        )
    }

    /**
     * Suspends until a multipart POST request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param textParams text fields to include
     * @param attachments file parts to include
     * @param responseSerializer serializer for the response body
     * @param progressListener optional upload progress listener
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <Response> postMultipartAwait(
        endpoint: String,
        textParams: Map<String, String> = emptyMap(),
        attachments: Map<String, StreamPart> = emptyMap(),
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener? = null,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<Response> = awaitRequest { callback ->
        postMultipart(
            endpoint = endpoint,
            textParams = textParams,
            attachments = attachments,
            responseSerializer = responseSerializer,
            progressListener = progressListener,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback,
        )
    }

    /**
     * Suspends until a multipart PUT request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param textParams text fields to include
     * @param attachments file parts to include
     * @param responseSerializer serializer for the response body
     * @param progressListener optional upload progress listener
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <Response> putMultipartAwait(
        endpoint: String,
        textParams: Map<String, String> = emptyMap(),
        attachments: Map<String, StreamPart> = emptyMap(),
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener? = null,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<Response> = awaitRequest { callback ->
        putMultipart(
            endpoint = endpoint,
            textParams = textParams,
            attachments = attachments,
            responseSerializer = responseSerializer,
            progressListener = progressListener,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback,
        )
    }

    /**
     * Suspends until a multipart PATCH request completes or the coroutine is canceled.
     *
     * @param endpoint relative API endpoint
     * @param textParams text fields to include
     * @param attachments file parts to include
     * @param responseSerializer serializer for the response body
     * @param progressListener optional upload progress listener
     * @param tag optional request tag for cancellation
     * @param headers additional request headers; generated authentication headers take precedence
     * @param retryPolicy request-specific retry policy, or `null` to use the configured default
     * @return the decoded result or a request failure
     */
    suspend fun <Response> patchMultipartAwait(
        endpoint: String,
        textParams: Map<String, String> = emptyMap(),
        attachments: Map<String, StreamPart> = emptyMap(),
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener? = null,
        tag: Any? = null,
        headers: Map<String, String> = emptyMap(),
        retryPolicy: RetryPolicy? = null
    ): RequestResult<Response> = awaitRequest { callback ->
        patchMultipart(
            endpoint = endpoint,
            textParams = textParams,
            attachments = attachments,
            responseSerializer = responseSerializer,
            progressListener = progressListener,
            tag = tag,
            headers = headers,
            retryPolicy = retryPolicy,
            callback = callback
        )
    }

    /**
     * Cancels all queued requests associated with the given tag.
     *
     * @param tag the tag identifying requests to cancel
     */
    fun cancelAll(tag: Any) {
        requestQueue.cancelAll(tag)
    }

    /* -------------------------------------------------
     * Internal methods
     * ------------------------------------------------- */

    private suspend fun <T> awaitRequest(
        register: ((RequestResult<T>) -> Unit) -> Request<*>,
    ): RequestResult<T> {
        val response = CompletableDeferred<RequestResult<T>>()
        val request = register { result ->
            if (!response.isCompleted) {
                response.complete(result)
            }
        }
        response.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                Log.e(DEBUG_VOLLEY_REQUEST, "canceled: ${request.url}", cause)
                request.cancel()
            } else {
                Log.i(DEBUG_VOLLEY_REQUEST, "completed: ${request.url}")
            }
        }
        return response.await()
    }

    private fun <T> executeStringRequest(
        method: Int,
        endpoint: String,
        body: String?,
        contentType: String?,
        responseSerializer: DeserializationStrategy<T>,
        tag: Any?,
        headers: Map<String, String>,
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<T>) -> Unit
    ): Request<*> {
        val request = object : StringRequest(
            method,
            resolveUrl(endpoint),
            { response -> callback(decodeResponse(response, responseSerializer)) },
            { error -> callback(RequestResult.Failure(error.toRequestError())) },
        ) {
            override fun getHeaders(): MutableMap<String, String> = headers.toMutableMap()
                .also { it.putAll(buildAuthHeaders()) }

            override fun getBodyContentType(): String =
                contentType ?: super.getBodyContentType()

            override fun getBody(): ByteArray? =
                body?.toByteArray(StandardCharsets.UTF_8)
        }

        request.setShouldCache(false)
        if (retryPolicy == null) {
            request.retryPolicy = commonPolicy
        } else {
            request.retryPolicy = retryPolicy
        }

        if (tag != null) request.tag = tag
        requestQueue.add(request)
        return request
    }

    private fun <Response> executeMultipart(
        method: Int,
        endpoint: String,
        textParams: Map<String, String>,
        attachments: Map<String, StreamPart>,
        responseSerializer: DeserializationStrategy<Response>,
        progressListener: UploadProgressListener?,
        tag: Any?,
        headers: Map<String, String>,
        retryPolicy: RetryPolicy? = null,
        callback: (RequestResult<Response>) -> Unit,
    ): Request<*> {
        val request = object : StreamingMultipartRequest(
            resolveUrl(endpoint),
            method,
            textParams,
            attachments,
            { networkResponse ->
                val charsetName = HttpHeaderParser.parseCharset(
                    networkResponse.headers,
                    StandardCharsets.UTF_8.name(),
                )
                val bodyText = String(networkResponse.data, Charset.forName(charsetName))
                callback(decodeResponse(bodyText, responseSerializer))
            },
            { error -> callback(RequestResult.Failure(error.toRequestError())) },
        ) {
            override fun getHeaders(): MutableMap<String, String> = headers.toMutableMap()
                .also { it.putAll(buildAuthHeaders()) }
        }

        request.setProgressListener(progressListener)
        request.setShouldCache(false)
        if (retryPolicy == null) {
            request.retryPolicy = commonMultipartPolicy
        } else {
            request.retryPolicy = retryPolicy
        }
        if (tag != null) request.tag = tag
        requestQueue.add(request)
        return request
    }

    private fun buildAuthHeaders(): MutableMap<String, String> {
        val headers = mutableMapOf("Accept" to "application/json")
        authorizationHeaderProvider()
            ?.takeIf(String::isNotBlank)
            ?.let { authorization -> headers["Authorization"] = authorization }
            ?: accessTokenProvider()
                ?.takeIf(String::isNotBlank)
                ?.let { token -> headers["Authorization"] = "Bearer $token" }
        return headers
    }

    private fun <T> decodeResponse(
        rawBody: String,
        responseSerializer: DeserializationStrategy<T>,
    ): RequestResult<T> = try {
        RequestResult.Success(json.decodeFromString(responseSerializer, rawBody))
    } catch (error: SerializationException) {
        RequestResult.Failure(
            RequestError(
                message = error.message ?: "The server response could not be decoded.",
                type = RequestError.ErrorType.Serialization,
                statusCode = null,
            ),
        )
    }

    private fun resolveUrl(endpoint: String): String {
        require(endpoint.isNotBlank()) { "The API endpoint cannot be blank." }
        require(!endpoint.contains("://")) { "Only relative API endpoints are accepted." }
        return "$normalizedBaseUrl/${endpoint.trimStart('/')}".also {
            Log.i(DEBUG_VOLLEY_CLIENT, "endpoint: $it")
        }
    }

    companion object {

        @Suppress("HttpUrlsUsage")
        private fun normalizeBaseUrl(rawUrl: String): String {
            val trimmed = rawUrl.trim()
                .trimEnd('/')

            require(
                trimmed.startsWith("http://") ||
                    trimmed.startsWith("https://")
            ) {
                "Base URL must start with http:// or https://"
            }

            return trimmed
        }

    }
}