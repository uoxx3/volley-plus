package com.github.uoxx3.volleyplus.request;

import java.io.IOException;
import java.io.OutputStream;

/**
 * Describes a request body that can be streamed directly to an output stream.
 */
public interface StreamableRequest {

    /**
     * Writes the request body to the supplied stream.
     *
     * @param stream the destination stream
     * @throws IOException if writing the request body fails
     */
    void writeBodyTo(OutputStream stream) throws IOException;

    /**
     * Returns the request body's exact length when known.
     *
     * @return the body length in bytes, or {@code -1} if unknown
     */
    default long getContentLength() {
        return -1L;
    }

}
