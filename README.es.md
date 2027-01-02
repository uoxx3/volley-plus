# VolleyPlus

[![JitPack](https://jitpack.io/v/uoxx3/volley-plus.svg)](https://jitpack.io/#uoxx3/volley-plus)

VolleyPlus es una biblioteca de networking para Android construida sobre [Google Volley](https://github.com/google/volley). Ofrece una API Kotlin tipada para operaciones HTTP, serialización JSON con `kotlinx.serialization`, compatibilidad con coroutines y carga multipart en streaming con seguimiento opcional del progreso.

## Para qué sirve y por qué usarla

Usa VolleyPlus para conectar una app Android con una API JSON o para subir archivos sin repetir la configuración de solicitudes Volley, serialización, autenticación y manejo de errores en cada endpoint.

La biblioteca incluye:

- Solicitudes GET y DELETE, y solicitudes POST, PUT y PATCH con cuerpo JSON.
- Cargas multipart POST, PUT y PATCH con campos de texto y archivos.
- API por callbacks y funciones suspend para coroutines.
- Resultados tipados de éxito y error mediante `RequestResult<T>` y `RequestError`.
- Autenticación Bearer o mediante un encabezado Authorization personalizado, encabezados adicionales por solicitud y políticas de reintento configurables.
- Envío multipart en streaming: los archivos se escriben a la red sin cargar primero el archivo completo en memoria; también se puede observar el progreso de carga.

Es útil si tu aplicación ya usa Volley o si quieres aprovechar su cola de solicitudes con una API Kotlin más concisa y tipada. VolleyPlus no sustituye tus modelos de API, el almacenamiento de credenciales ni la implementación del servidor.

## Instalar

Agrega JitPack a los repositorios en **settings.gradle.kts** (conserva los repositorios que ya tengas):

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven { url = uri("https://jitpack.io") }
    }
}
```

Agrega la biblioteca y las dependencias cuyas APIs se usan directamente en los ejemplos al **build.gradle.kts** del módulo de la app:

```kotlin
dependencies {
    implementation("com.github.uoxx3:volleyplus:0.1.2")
    implementation("com.android.volley:volley:1.2.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.13.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
}
```

VolleyPlus requiere Android API 26 o posterior. Para usar modelos con `@Serializable` y los métodos generados `.serializer()`, aplica el plugin de Kotlin Serialization usando la misma versión de Kotlin que usa la app:

```kotlin
plugins {
    kotlin("plugin.serialization") version "<versión-de-Kotlin-de-la-app>"
}
```

La app también necesita permiso de acceso a Internet en su manifiesto:

```xml
<uses-permission android:name="android.permission.INTERNET" />
```

## Crear un cliente

La URL base debe ser una URL absoluta `http://` o `https://`. Pasa rutas relativas a los métodos de solicitud. El cliente agrega `Accept: application/json` de forma predeterminada.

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

`authorizationHeaderProvider` puede proporcionar un encabezado Authorization completo. Si devuelve `null`, se usa `accessTokenProvider` para generar `Authorization: Bearer <token>`. También se pueden especificar encabezados por solicitud; los encabezados de autenticación y los valores predeterminados generados por el cliente prevalecen sobre los encabezados proporcionados con el mismo nombre.

## Enviar una solicitud tipada

Usa la API suspend desde un scope de coroutines, como `viewModelScope` o `lifecycleScope`. Pasa el serializer generado para el tipo de respuesta:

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

También están disponibles `deleteAwait`, `postJsonAwait`, `putJsonAwait` y `patchJsonAwait`. Las solicitudes JSON de escritura reciben el valor y su serializer. Por ejemplo:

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

Cada solicitud puede recibir también una `RetryPolicy` de Volley. Si no se especifica, el cliente usa `commonPolicy` para solicitudes regulares y `commonMultipartPolicy` para multipart. La política multipart predeterminada tiene un timeout de 60 segundos y no reintenta; la política regular usa los valores predeterminados de Volley.

## Subir datos multipart

Crea un `StreamPart` para cada archivo y pásalo en el mapa `attachments`. `fromFile`, `fromPath` y `fromUri` transmiten el contenido en streaming; también están disponibles `fromBytes`, `fromJson` y `fromReader`. El archivo o stream se consume al enviar la solicitud.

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
        textParams = mapOf("description" to "Foto del partido"),
        attachments = mapOf(
            "file" to StreamPart.fromFile(file, "image/jpeg"),
        ),
        responseSerializer = UploadReceipt.serializer(),
        progressListener = UploadProgressListener { sentBytes, totalBytes ->
            // totalBytes es -1 si se desconoce el tamaño de la solicitud.
            updateUploadProgress(sentBytes, totalBytes)
        },
    )

    when (result) {
        is RequestResult.Success -> showReceipt(result.data)
        is RequestResult.Failure -> showError(result.error.message)
    }
}
```

Para un `Uri` del Storage Access Framework o de la galería, usa `StreamPart.fromUri(contentResolver, uri, fallbackFileName)`. Los callbacks de progreso se ejecutan en el hilo principal. También puedes usar los métodos por callback `postMultipart`, `putMultipart` y `patchMultipart`.

## Errores y cancelación

`RequestResult.Success<T>` contiene la respuesta decodificada. `RequestResult.Failure` contiene un `RequestError` con un mensaje, un `ErrorType` (`Http`, `Network` o `Serialization`) y un código HTTP opcional. La extensión Volley `toRequestError()` convierte errores Volley a este formato y, si está disponible, prefiere como mensaje el cuerpo UTF-8 no vacío de la respuesta.

Los métodos por callback devuelven el `Request` de Volley, que puedes cancelar directamente. También puedes asignar una etiqueta y llamar a `client.cancelAll(tag)` para cancelar todas las solicitudes asociadas a ella. Si se cancela la coroutine que ejecuta un método suspend, también se cancela la solicitud Volley correspondiente.
