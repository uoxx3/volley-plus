package com.github.uoxx3.volleyplus.request;

import com.android.volley.NetworkResponse;
import com.android.volley.Request;
import com.android.volley.Response;

import org.intellij.lang.annotations.MagicConstant;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.OutputStream;
import java.util.Map;

public class StreamingMultipartRequest extends Request<NetworkResponse> implements StreamableRequest {

    public StreamingMultipartRequest(
        @NotNull String url,
        @MagicConstant(
            intValues = {Method.POST, Method.PUT, Method.PATCH}
        )
        int method,
        @Nullable Map<String, String> textParams,
        @Nullable Map<String, AutoCloseable> attachments,
        Response.@Nullable ErrorListener errorListener
    ) {
        super(method, url, errorListener);

    }


    @Override
    protected Response<NetworkResponse> parseNetworkResponse(NetworkResponse networkResponse) {
        return null;
    }

    @Override
    protected void deliverResponse(NetworkResponse networkResponse) {

    }

    @Override
    public void writeBodyTo(OutputStream stream) {

    }

    @Override
    public long getContentLength() {
        return StreamableRequest.super.getContentLength();
    }
}
