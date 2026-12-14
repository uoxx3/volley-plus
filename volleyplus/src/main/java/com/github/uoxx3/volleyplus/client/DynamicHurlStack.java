package com.github.uoxx3.volleyplus.client;

import com.android.volley.AuthFailureError;
import com.android.volley.Header;
import com.android.volley.Request;
import com.android.volley.toolbox.HttpResponse;
import com.android.volley.toolbox.HurlStack;
import com.github.uoxx3.volleyplus.request.StreamableRequest;

import org.intellij.lang.annotations.MagicConstant;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLConnection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class DynamicHurlStack extends HurlStack {

    @SuppressWarnings({"MagicConstant", "SimplifyStreamApiCallChains"})
    @Override
    public HttpResponse executeRequest(
        Request<?> request,
        Map<String, String> additionalHeaders
    ) throws IOException, AuthFailureError {
        // Fallback to default behavior
        if (!(request instanceof StreamableRequest streamRequest)) {
            return super.executeRequest(request, additionalHeaders);
        }

        // Generate new streaming request
        URL           requestUlr = new URL(request.getUrl());
        URLConnection connection = requestUlr.openConnection();

        if (!(connection instanceof HttpURLConnection httpConnection)) {
            throw new IOException("Invalid HttpConnection");
        }

        // Configure general connection
        connection.setConnectTimeout(request.getTimeoutMs());
        connection.setReadTimeout(request.getTimeoutMs());
        connection.setUseCaches(false);
        connection.setDoInput(true);
        connection.setDoOutput(true);

        // Configure http connection
        int requestMethod = request.getMethod();
        assert requestMethod > -1 && requestMethod < 8 : "Invalid request method";

        httpConnection.setRequestMethod(getHttpMethodName(requestMethod));
        long contentLength = streamRequest.getContentLength();

        // Configure content-Length
        if (contentLength >= 0) {
            httpConnection.setFixedLengthStreamingMode(contentLength);
        } else {
            httpConnection.setChunkedStreamingMode(0);
        }

        // Configure headers
        Set<Map.Entry<String, String>> allHeaders = Stream.of(
                request.getHeaders().entrySet(),
                additionalHeaders.entrySet()
            )
            .flatMap(Set::stream)
            .collect(Collectors.toSet());

        for (Map.Entry<String, String> header : allHeaders) {
            httpConnection.setRequestProperty(header.getKey(), header.getValue());
        }

        // Write to output stream
        try (OutputStream outStream = httpConnection.getOutputStream()) {
            streamRequest.writeBodyTo(outStream);
        }

        int responseCode = httpConnection.getResponseCode();
        if (responseCode == -1) {
            throw new IOException("It has not been possible to obtain the response code from the HttpUrlConnection object");
        }

        List<Header> responseHeaders = httpConnection.getHeaderFields()
            .entrySet()
            .stream()
            .flatMap((map) -> {
                String       key     = map.getKey();
                List<String> entries = map.getValue();

                // Generate new list depending on the key
                if (key == null) return Stream.of();

                return entries.stream()
                    .map(value -> new Header(key, value));
            }).collect(Collectors.toList());

        InputStream inputStream = responseCode < 400 ?
            httpConnection.getInputStream() :
            httpConnection.getErrorStream();

        return new HttpResponse(
            responseCode,
            responseHeaders,
            httpConnection.getContentLength(),
            inputStream
        );
    }


    protected @NotNull String getHttpMethodName(
        @MagicConstant(
            intValues = {
                Request.Method.GET,
                Request.Method.POST,
                Request.Method.PUT,
                Request.Method.DELETE,
                Request.Method.HEAD,
                Request.Method.OPTIONS,
                Request.Method.TRACE,
                Request.Method.PATCH
            },
            valuesFromClass = Request.Method.class
        ) int method
    ) {
        return switch (method) {
            case Request.Method.POST -> "POST";
            case Request.Method.PUT -> "PUT";
            case Request.Method.DELETE -> "DELETE";
            case Request.Method.HEAD -> "HEAD";
            case Request.Method.OPTIONS -> "OPTIONS";
            case Request.Method.TRACE -> "TRACE";
            case Request.Method.PATCH -> "PATCH";
            default -> "GET";
        };
    }
}
