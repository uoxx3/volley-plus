package com.github.uoxx3.volleyplus.listener;

@FunctionalInterface
public interface UploadProgressListener {
    /**
     * Se invoca en el hilo principal (UI Thread) conforme se escriben bytes en la red.
     *
     * @param bytesWritten Bytes enviados hasta el momento.
     * @param totalBytes   Total de bytes de la petición, o -1L si el tamaño es desconocido (modo chunked).
     */
    void onProgress(long bytesWritten, long totalBytes);
}
