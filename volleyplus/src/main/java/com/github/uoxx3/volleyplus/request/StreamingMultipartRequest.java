package com.github.uoxx3.volleyplus.request;

import androidx.annotation.NonNull;

import com.android.volley.NetworkResponse;
import com.android.volley.Request;
import com.android.volley.Response;
import com.android.volley.toolbox.HttpHeaderParser;
import com.github.uoxx3.volleyplus.io.CountingOutputStream;
import com.github.uoxx3.volleyplus.listener.UploadProgressListener;

import org.intellij.lang.annotations.MagicConstant;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class StreamingMultipartRequest extends Request<NetworkResponse> implements StreamableRequest {

    private static final String LINE_END    = "\r\n";
    private static final String TWO_HYPHENS = "--";

    private final String                             boundary;
    private final Map<String, String>                textParams;
    private final Map<String, StreamPart>            attachments;
    private final Response.Listener<NetworkResponse> listener;

    private @Nullable UploadProgressListener progressListener;

    public StreamingMultipartRequest(
        @NotNull String url,
        @MagicConstant(intValues = {Method.POST, Method.PUT, Method.PATCH}) int method,
        @Nullable Map<String, String> textParams,
        @Nullable Map<String, StreamPart> attachParams,
        @Nullable Response.Listener<NetworkResponse> listener,
        @Nullable Response.ErrorListener errorListener
    ) {
        super(method, url, errorListener);
        this.boundary = "volley_plus-" + System.currentTimeMillis();
        this.textParams = new HashMap<>();
        this.attachments = new HashMap<>();
        this.listener = listener;

        if (textParams != null) this.textParams.putAll(textParams);
        if (attachParams != null) this.attachments.putAll(attachParams);
    }

    public StreamingMultipartRequest addText(@NotNull String key, @NotNull String value) {
        textParams.put(key, value);
        return this;
    }

    public StreamingMultipartRequest addAttachment(@NotNull String key, @NotNull StreamPart part) {
        attachments.put(key, part);
        return this;
    }

    public StreamingMultipartRequest setProgressListener(@Nullable UploadProgressListener listener) {
        this.progressListener = listener;
        return this;
    }

    @Override
    public String getBodyContentType() {
        return "multipart/form-data; boundary=" + boundary;
    }

    @Override
    public byte[] getBody() {
        return null;
    }

    @Override
    public long getContentLength() {
        long totalLength = 0L;

        // 1. Sumar bytes de parámetros de texto
        for (Map.Entry<String, String> entry : textParams.entrySet()) {
            byte[] headerBytes = buildTextPartHeader(entry.getKey()).getBytes(StandardCharsets.UTF_8);
            byte[] valueBytes  = entry.getValue().getBytes(StandardCharsets.UTF_8);
            totalLength += headerBytes.length + valueBytes.length + LINE_END.length();
        }

        // 2. Sumar bytes de archivos / streams
        for (Map.Entry<String, StreamPart> entry : attachments.entrySet()) {
            StreamPart part       = entry.getValue();
            long       partLength = part.getContentLength();

            // Si algún stream no conoce su tamaño (ej. Reader o InputStream puro),
            // devolvemos -1L para que DynamicHurlStack use setChunkedStreamingMode(0)
            if (partLength < 0) {
                return -1L;
            }

            byte[] headerBytes = buildFilePartHeader(entry.getKey(), part).getBytes(StandardCharsets.UTF_8);
            totalLength += headerBytes.length + partLength + LINE_END.length();
        }

        // 3. Cierre final del multipart
        byte[] closingBytes = (TWO_HYPHENS + boundary + TWO_HYPHENS + LINE_END).getBytes(StandardCharsets.UTF_8);
        totalLength += closingBytes.length;

        return totalLength;
    }

    @Override
    public void writeBodyTo(@NotNull OutputStream rawStream) throws IOException {
        // Si hay listener, envolvemos el stream; si no, usamos el rawStream sin overhead
        OutputStream stream = (progressListener != null)
            ? new CountingOutputStream(rawStream, getContentLength(), progressListener)
            : rawStream;

        // 1. Escribir campos de texto
        for (Map.Entry<String, String> entry : textParams.entrySet()) {
            stream.write(buildTextPartHeader(entry.getKey()).getBytes(StandardCharsets.UTF_8));
            stream.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
            stream.write(LINE_END.getBytes(StandardCharsets.UTF_8));
        }

        // 2. Escribir adjuntos en streaming (copyStream sigue intacto con su buffer de 8 KiB)
        for (Map.Entry<String, StreamPart> entry : attachments.entrySet()) {
            StreamPart part = entry.getValue();
            stream.write(buildFilePartHeader(entry.getKey(), part).getBytes(StandardCharsets.UTF_8));
            part.writeTo(stream);
            stream.write(LINE_END.getBytes(StandardCharsets.UTF_8));
        }

        // 3. Cierre del boundary
        stream.write((TWO_HYPHENS + boundary + TWO_HYPHENS + LINE_END).getBytes(StandardCharsets.UTF_8));
        stream.flush(); // Dispara la última notificación al 100 %
    }

    @NonNull
    @Contract(pure = true)
    private String buildTextPartHeader(String key) {
        return TWO_HYPHENS + boundary + LINE_END +
            "Content-Disposition: form-data; name=\"" + key + "\"" + LINE_END +
            "Content-Type: text/plain; charset=UTF-8" + LINE_END +
            LINE_END;
    }

    @NonNull
    private String buildFilePartHeader(String key, @NonNull StreamPart part) {
        return TWO_HYPHENS + boundary + LINE_END +
            "Content-Disposition: form-data; name=\"" + key + "\"; filename=\"" + part.getFileName() + "\"" + LINE_END +
            "Content-Type: " + part.getContentType() + LINE_END +
            LINE_END;
    }

    @Override
    protected Response<NetworkResponse> parseNetworkResponse(NetworkResponse response) {
        return Response.success(response, HttpHeaderParser.parseCacheHeaders(response));
    }

    @Override
    protected void deliverResponse(NetworkResponse response) {
        if (listener != null) {
            listener.onResponse(response);
        }
    }
}