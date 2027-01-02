# VolleyPlus

[![JitPack](https://jitpack.io/v/uoxx3/volley-plus.svg)](https://jitpack.io/#uoxx3/volley-plus)

VolleyPlus is an Android networking library built on top of [Google Volley](https://github.com/google/volley). It provides a typed Kotlin API for HTTP operations, JSON serialization with `kotlinx.serialization`, coroutine support, and streaming multipart uploads with optional progress tracking.

## What it is for and why use it

Use VolleyPlus to connect an Android app to a JSON API or upload files without repeating Volley request setup, serialization, authentication, and error-handling code for each endpoint.

The library provides:

- GET and DELETE requests, and JSON POST, PUT, and PATCH requests.
- Multipart POST, PUT, and PATCH uploads with text fields and file parts.
- Callback-based APIs and suspending functions for coroutines.
- Typed success and failure results through `RequestResult<T>` and `RequestError`.
- Bearer-token or custom Authorization headers, additional per-request headers, and configurable retry policies.
- Streaming multipart uploads: file contents are written to the network without first buffering the entire file in memory; upload progress can also be observed.

VolleyPlus is useful if your app already uses Volley or if you want to use its request queue with a concise, typed Kotlin API. It does not replace your API models, credential storage, or server implementation.

## Installation

Add JitPack to the repositories in **settings.gradle.kts** (keep your existing repositories):

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Add the library and the dependencies whose APIs are used directly in the examples to your app module’s **build.gradle.kts**:

```kotlin
dependencies {
    implementation("com.github.uoxx3:volleyplus:0.1.2")
    implementation("com.android.volley:volley:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
}
```

VolleyPlus requires Android API 26 or newer. To use `@Serializable` models and generated `.serializer()` methods, apply the Kotlin Serialization plugin using the same Kotlin version as your app’s Kotlin plugin:

```kotlin
plugins {
    kotlin("plugin.serialization") version "<your-app-kotlin-version>"
}
```

Your app also needs internet access declared in its manifest:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

## Create a client

The base URL must be an absolute `http://` or `https://` URL. Pass relative paths to the request methods. The client adds `Accept: application/json` by default.

```kotlin
import android.content.Context
import com.github.uoxx3.volleyplus.client.VolleyPlusClient
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class User(
    val id: Long,
    val name: String,
)

class Api(context: Context, tokenStore: TokenStore) {
    val client = VolleyPlusClient(
        context = context.applicationContext,
        baseUrl = "https://api.example.com/v1",
        accessTokenProvider = { tokenStore.accessToken },
        json = Json { ignoreUnknownKeys = true },
    )
}
```

`authorizationHeaderProvider` can provide a complete Authorization header. If it returns `null`, `accessTokenProvider` is used to create `Authorization: Bearer <token>`. You can also specify per-request headers; generated authentication and default headers take precedence over provided headers with the same name.

## Make a typed request

Use the suspending API from a coroutine scope, such as `viewModelScope` or `lifecycleScope`. Pass the generated serializer for the response type:

```kotlin
import com.github.uoxx3.volleyplus.request.RequestResult

suspend fun loadUser(client: VolleyPlusClient, userId: Long) {
    when (val result = client.getAwait("users/$userId", User.serializer())) {
        is RequestResult.Success -> showUser(result.data)
        is RequestResult.Failure -> {
            val error = result.error
            showError("${error.message} (HTTP ${error.statusCode ?: "n/a"})")
        }
    }
}
```

The client also provides `deleteAwait`, `postJsonAwait`, `putJsonAwait`, and `patchJsonAwait`. JSON write requests take both the value and its serializer. For example:

```kotlin
@Serializable
data class CreateUser(val name: String)

val result = client.postJsonAwait(
    endpoint = "users",
    body = CreateUser(name = "Ada"),
    bodySerializer = CreateUser.serializer(),
    responseSerializer = User.serializer(),
    headers = mapOf("X-Request-Source" to "android"),
)
```

Each request can also receive a Volley `RetryPolicy`. If none is provided, the client uses `commonPolicy` for regular requests and `commonMultipartPolicy` for multipart requests. The default multipart policy has a 60-second timeout and no retries; the regular request policy uses Volley defaults.

## Upload multipart data

Create a `StreamPart` for each attachment and pass it in the `attachments` map. `fromFile`, `fromPath`, and `fromUri` stream their contents; `fromBytes`, `fromJson`, and `fromReader` are also available. The file or stream is consumed when the request is sent.

```kotlin
import com.github.uoxx3.volleyplus.listener.UploadProgressListener
import com.github.uoxx3.volleyplus.request.RequestResult
import com.github.uoxx3.volleyplus.request.StreamPart
import java.io.File

@Serializable
data class UploadReceipt(val id: String)

suspend fun upload(client: VolleyPlusClient, file: File) {
    val result = client.postMultipartAwait(
        endpoint = "uploads",
        textParams = mapOf("description" to "Match photo"),
        attachments = mapOf(
            "file" to StreamPart.fromFile(file, "image/jpeg"),
        ),
        responseSerializer = UploadReceipt.serializer(),
        progressListener = UploadProgressListener { sentBytes, totalBytes ->
            // totalBytes is -1 when the request size is unknown.
            updateUploadProgress(sentBytes, totalBytes)
        },
    )

    when (result) {
        is RequestResult.Success -> showReceipt(result.data)
        is RequestResult.Failure -> showError(result.error.message)
    }
}
```

For a Storage Access Framework or gallery `Uri`, use `StreamPart.fromUri(contentResolver, uri, fallbackFileName)`. Progress callbacks run on the main thread. You can also use the callback-based `postMultipart`, `putMultipart`, and `patchMultipart` methods.

## Errors and cancellation

`RequestResult.Success<T>` contains the decoded response. `RequestResult.Failure` contains a `RequestError` with a message, an `ErrorType` (`Http`, `Network`, or `Serialization`), and an optional HTTP status code. The Volley extension `toRequestError()` converts Volley errors to this format and prefers a non-empty UTF-8 response body as the message when available.

Callback-based methods return the Volley `Request`, which you can cancel directly. You can also assign a tag and call `client.cancelAll(tag)` to cancel all requests associated with it. Cancelling the coroutine running a suspending method also cancels its Volley request.
