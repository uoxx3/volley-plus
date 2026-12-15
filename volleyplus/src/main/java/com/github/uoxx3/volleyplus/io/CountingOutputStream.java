package com.github.uoxx3.volleyplus.io;

import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.github.uoxx3.volleyplus.listener.UploadProgressListener;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;

public class CountingOutputStream extends FilterOutputStream {

    private static final long NOTIFY_INTERVAL_MS = 60L; // ~16 actualizaciones por segundo (fluido y ligero)

    private final long                   totalBytes;
    private final UploadProgressListener listener;
    private final Handler                mainHandler;

    private long bytesWritten   = 0L;
    private long lastNotifyTime = 0L;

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

    @Override
    public void write(byte[] b, int off, int len) throws IOException {
        // Escribimos directamente al stream subyacente (no usar super.write(b, off, len) porque llama byte a byte)
        out.write(b, off, len);
        bytesWritten += len;
        notifyProgressIfNeeded(false);
    }

    @Override
    public void write(int b) throws IOException {
        out.write(b);
        bytesWritten++;
        notifyProgressIfNeeded(false);
    }

    @Override
    public void flush() throws IOException {
        out.flush();
        // Asegura notificar el estado final exacto al vaciar el buffer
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