package com.github.uoxx3.volleyplus.request

/**
 * Represents either a successfully decoded response or a request failure.
 *
 * @param T the success value type
 */
sealed interface RequestResult<out T> {
    /**
     * A successfully decoded response.
     *
     * @property data the decoded response value
     */
    data class Success<T>(val data: T) : RequestResult<T>

    /**
     * A failed request with a classified error.
     *
     * @property error details about the request failure
     */
    data class Failure(val error: RequestError) : RequestResult<Nothing>
}

/**
 * Describes why an API request failed.
 *
 * @property message a human-readable description of the failure
 * @property type the category of failure
 * @property statusCode the HTTP status code, when a server response is available
 */
data class RequestError(
    val message: String,
    val type: ErrorType,
    val statusCode: Int? = null
) {
    /** Category of a failed request. */
    enum class ErrorType {
        /** The server returned an unsuccessful HTTP response. */
        Http,

        /** The request failed before a usable server response was received. */
        Network,

        /** The response body could not be decoded. */
        Serialization,
    }
}