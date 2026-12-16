package com.github.uoxx3.volleyplus.listener;

/**
 * Receives byte-count updates while a request body is uploaded.
 */
@FunctionalInterface
public interface UploadProgressListener {
    /**
     * Called on the main (UI) thread as bytes are written to the network.
     *
     * @param bytesWritten the number of bytes written so far
     * @param totalBytes   the total request size, or {@code -1} if unknown (chunked mode)
     */
    void onProgress(long bytesWritten, long totalBytes);
}
