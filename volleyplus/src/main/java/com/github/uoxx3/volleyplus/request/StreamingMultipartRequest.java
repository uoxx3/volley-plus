package com.github.uoxx3.volleyplus.request;

import androidx.annotation.NonNull;

import com.android.volley.NetworkResponse;
import com.android.volley.Request;
import com.android.volley.Response;
import com.android.volley.toolbox.HttpHeaderParser;
import com.github.uoxx3.volleyplus.io.CountingOutputStream;
import com.github.uoxx3.volleyplus.listener.UploadProgressListener;
import com.github.uoxx3.volleyplus.utilities.Strings;

import org.intellij.lang.annotations.MagicConstant;
import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.OutputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * A Volley request that streams multipart form data without buffering attachments in memory.
 *
 * <p>Text fields and attachments can be added before the request is sent. Upload progress can
 * optionally be observed through a {@link UploadProgressListener}.</p>
 */
public class StreamingMultipartRequest extends Request<NetworkResponse> implements StreamableRequest {

    private static final String LINE_END    = "\r\n";
    private static final String TWO_HYPHENS = "--";

    private final String                             boundary;
    private final Map<String, String>                textParams;
    private final Map<String, StreamPart>            attachments;
    private final Response.Listener<NetworkResponse> listener;

    private @Nullable UploadProgressListener progressListener;

    /**
     * Creates a multipart request with optional initial text fields and attachments.
     *
     * @param url           the request URL
     * @param method        the HTTP method; POST, PUT, or PATCH
     * @param textParams    initial text fields, or {@code null}
     * @param attachParams  initial file parts, or {@code null}
     * @param listener      the response listener, or {@code null}
     * @param errorListener the error listener, or {@code null}
     */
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

    /**
     * Creates a multipart request with the given method and no initial fields or attachments.
     *
     * @param url           the request URL
     * @param method        the HTTP method; POST, PUT, or PATCH
     * @param listener      the response listener, or {@code null}
     * @param errorListener the error listener, or {@code null}
     */
    public StreamingMultipartRequest(
        @NotNull String url,
        @MagicConstant(intValues = {Method.POST, Method.PUT, Method.PATCH}) int method,
        @Nullable Response.Listener<NetworkResponse> listener,
        @Nullable Response.ErrorListener errorListener
    ) {
        this(url, method, null, null, listener, errorListener);
    }

    /**
     * Creates a multipart POST request with no initial fields or attachments.
     *
     * @param url           the request URL
     * @param listener      the response listener, or {@code null}
     * @param errorListener the error listener, or {@code null}
     */
    public StreamingMultipartRequest(
        @NotNull String url,
        @Nullable Response.Listener<NetworkResponse> listener,
        @Nullable Response.ErrorListener errorListener
    ) {
        this(url, Method.POST, null, null, listener, errorListener);
    }

    /**
     * Adds a text field to this request.
     *
     * @param key   the field name
     * @param value the field value
     * @return this request
     */
    public StreamingMultipartRequest addText(@NotNull String key, @NotNull String value) {
        textParams.put(key, value);
        return this;
    }

    /**
     * Adds an attachment to this request.
     *
     * @param key  the form field name
     * @param part the part to upload
     * @return this request
     */
    public StreamingMultipartRequest addAttachment(@NotNull String key, @NotNull StreamPart part) {
        attachments.put(key, part);
        return this;
    }

    /**
     * Sets the optional listener for upload progress updates.
     *
     * @param listener the listener, or {@code null} to disable progress updates
     * @return this request
     */
    public StreamingMultipartRequest setProgressListener(@Nullable UploadProgressListener listener) {
        this.progressListener = listener;
        return this;
    }

    /**
     * Returns the multipart content type including this request's boundary.
     *
     * @return the multipart content type
     */
    @Override
    public String getBodyContentType() {
        return "multipart/form-data; boundary=" + boundary;
    }

    /**
     * Returns {@code null} because this request body is streamed by {@link #writeBodyTo(OutputStream)}.
     *
     * @return {@code null}
     */
    @Override
    public byte[] getBody() {
        return null;
    }

    /**
     * Returns the exact multipart body length when all attachment sizes are known.
     *
     * @return the body length in bytes, or {@code -1} if any attachment size is unknown
     */
    @Override
    public long getContentLength() {
        long totalLength = 0L;

        // 1. Text fields: header + LINE_END + value + LINE_END
        for (Map.Entry<String, String> entry : textParams.entrySet()) {
            totalLength += Strings.stringByteSizeMultiple(
                buildTextPartHeader(entry.getKey()),
                LINE_END,
                entry.getValue(),
                LINE_END
            );
        }

        // 2. Attachments: (header + LINE_END + LINE_END) + part length
        for (Map.Entry<String, StreamPart> entry : attachments.entrySet()) {
            StreamPart part       = entry.getValue();
            long       partLength = part.getContentLength();

            if (partLength < 0) {
                return -1L;
            }

            totalLength += Strings.stringByteSizeMultiple(
                buildFilePartHeader(entry.getKey(), part),
                LINE_END,
                LINE_END
            ) + partLength;
        }

        // 3. Final multipart boundary
        totalLength += Strings.stringByteSizeMultiple(
            TWO_HYPHENS,
            boundary,
            TWO_HYPHENS,
            LINE_END
        );

        return totalLength;
    }

    /**
     * Streams this request's multipart body to the supplied output stream.
     *
     * @param rawStream the destination stream
     * @throws IOException if writing a field or attachment fails
     */
    @Override
    public void writeBodyTo(@NotNull OutputStream rawStream) throws IOException {
        OutputStream stream = (progressListener != null)
            ? new CountingOutputStream(rawStream, getContentLength(), progressListener)
            : rawStream;

        // 1. Text fields followed by LINE_END
        for (Map.Entry<String, String> entry : textParams.entrySet()) {
            stream.write(Strings.bytesMultiple(
                buildTextPartHeader(entry.getKey()),
                LINE_END,
                entry.getValue(),
                LINE_END
            ));
        }

        // 2. Attachments with LINE_END before and after part.writeTo(stream)
        for (Map.Entry<String, StreamPart> entry : attachments.entrySet()) {
            StreamPart part = entry.getValue();

            stream.write(Strings.bytesMultiple(
                buildFilePartHeader(entry.getKey(), part),
                LINE_END
            ));
            part.writeTo(stream);
            stream.write(Strings.bytes(LINE_END));
        }

        // 3. Final multipart boundary
        stream.write(Strings.bytesMultiple(
            TWO_HYPHENS,
            boundary,
            TWO_HYPHENS,
            LINE_END
        ));
        stream.flush();
    }

    @NonNull
    @Contract(pure = true)
    private String buildTextPartHeader(String key) {
        return TWO_HYPHENS +
            boundary +
            LINE_END +
            String.format("Content-Disposition: form-data; name=\"%s\"", key) +
            LINE_END +
            "Content-Type: text/plain; charset=UTF-8" +
            LINE_END;
    }

    @NonNull
    private String buildFilePartHeader(String key, @NonNull StreamPart part) {
        return TWO_HYPHENS +
            boundary +
            LINE_END +
            String.format("Content-Disposition: form-data; name=\"%s\"; filename=\"%s\"", key, part.getFileName()) +
            LINE_END +
            String.format("Content-Type: %s", part.getContentType()) +
            LINE_END;
    }

    /**
     * Wraps the network response with Volley cache metadata.
     *
     * @param response the network response
     * @return a successful Volley response
     */
    @Override
    protected Response<NetworkResponse> parseNetworkResponse(NetworkResponse response) {
        return Response.success(response, HttpHeaderParser.parseCacheHeaders(response));
    }

    /**
     * Delivers the response to the configured response listener, if present.
     *
     * @param response the response to deliver
     */
    @Override
    protected void deliverResponse(NetworkResponse response) {
        if (listener != null) {
            listener.onResponse(response);
        }
    }
}