package com.github.uoxx3.volleyplus.request;

import java.io.OutputStream;

public interface StreamableRequest {

    void writeBodyTo(OutputStream stream);

    default long getContentLength() {
        return -1L;
    }

}
