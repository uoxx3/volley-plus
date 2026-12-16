package com.github.uoxx3.volleyplus.io;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.github.uoxx3.volleyplus.listener.UploadProgressListener;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/**
 * An output stream that counts written bytes and reports upload progress on the main thread.
 */
public class CountingOutputStream extends FilterOutputStream {

    private static final long NOTIFY_INTERVAL_MS = 60L; // About 16 updates per second with modest overhead.

    private final long                   totalBytes;
    private final UploadProgressListener listener;
    private final Handler                mainHandler;

    private long bytesWritten   = 0L;
    private long lastNotifyTime = 0L;

    /**
     * Creates a counting stream that reports progress to the supplied listener.
     *
     * @param out        the stream to write to
     * @param totalBytes the total number of bytes expected, or a negative value if unknown
     * @param listener   the listener that receives upload progress updates
     */
    public CountingOutputStream(
        @NonNull OutputStream out,
        long totalBytes,
        @NonNull UploadProgressListener listener
    ) {
        super(out);
        this.totalBytes = totalBytes;
        this.listener = listener;
        this.mainHandler = new Handler(Looper.getMainLooper());
    }

    /**
     * Writes a byte range and updates the progress count.
     *
     * @param b   the byte array containing the data
     * @param off the starting offset in the array
     * @param len the number of bytes to write
     * @throws IOException if writing to the underlying stream fails
     */
    @Override
    public void write(byte[] b, int off, int len) throws IOException {
        // Write directly to the underlying stream; FilterOutputStream.write(byte[], int, int) delegates byte by byte.
        out.write(b, off, len);
        bytesWritten += len;
        notifyProgressIfNeeded(false);
    }

    /**
     * Writes one byte and updates the progress count.
     *
     * @param b the byte to write
     * @throws IOException if writing to the underlying stream fails
     */
    @Override
    public void write(int b) throws IOException {
        out.write(b);
        bytesWritten++;
        notifyProgressIfNeeded(false);
    }

    /**
     * Flushes the underlying stream and reports the latest progress.
     *
     * @throws IOException if flushing the underlying stream fails
     */
    @Override
    public void flush() throws IOException {
        out.flush();
        // Ensure the exact final progress is reported when the buffer is flushed.
        notifyProgressIfNeeded(true);
    }

    private void notifyProgressIfNeeded(boolean force) {
        long    now         = System.currentTimeMillis();
        boolean isCompleted = totalBytes > 0 && bytesWritten >= totalBytes;

        if (force || isCompleted || (now - lastNotifyTime) >= NOTIFY_INTERVAL_MS) {
            lastNotifyTime = now;
            final long currentBytes = bytesWritten;
            mainHandler.post(() -> listener.onProgress(currentBytes, totalBytes));
        }
    }
}