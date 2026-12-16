package com.github.uoxx3.volleyplus.request

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StreamingMultipartRequestUnitTest {

    @Test
    fun exampleStdoutRequest() {
        val appCtx = InstrumentationRegistry.getInstrumentation().targetContext
        val assets = appCtx.assets

        val request = StreamingMultipartRequest(
            "https://google.com",
            null, null
        )
            .addText("name", "uoxx3")
            .addText("password", "1234")
            .addAttachment(
                "data", StreamPart.fromInputStream(
                    assets.open("example.json"),
                    "example.json",
                    "application/json",
                    -1L
                )
            ).addAttachment(
                "picture", StreamPart.fromInputStream(
                    assets.open("picture.png"),
                    "picture.png",
                    "image/png",
                    -1L
                )
            )

        request.writeBodyTo(System.out)
    }


}