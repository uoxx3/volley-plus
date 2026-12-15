package com.github.uoxx3.volleyplus.request;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import androidx.annotation.NonNull;

import org.jetbrains.annotations.Contract;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

public abstract class StreamPart {
    // 8KiB
    private static final int    BUFFER_SIZE = 8 << 10;
    private final        String fileName;
    private final        String contentType;

    protected StreamPart(@NotNull String fileName, @Nullable String contentType) {
        this.fileName = fileName;
        this.contentType = contentType != null ? contentType : "application/octet-stream";
    }

    public @NotNull String getFileName() {
        return fileName;
    }

    public @NotNull String getContentType() {
        return contentType;
    }

    /**
     * Devuelve el tamaño exacto en bytes si se conoce, o -1L si es desconocido (ej. InputStream puro).
     */
    public long getContentLength() {
        return -1L;
    }

    /**
     * Escribe los bytes de esta parte en el OutputStream sin cargar todo en RAM.
     */
    public abstract void writeTo(@NotNull OutputStream out) throws IOException;

    // =========================================================================
    // MÉTODOS DE FÁBRICA PARA CADA TIPO DE DATO
    // =========================================================================

    @NonNull
    @Contract("_, _ -> new")
    public static StreamPart fromFile(@NotNull File file, @Nullable String contentType) {
        return new StreamPart(file.getName(), contentType) {
            @Override
            public long getContentLength() {
                return file.exists() ? file.length() : -1L;
            }

            @Override
            public void writeTo(@NotNull OutputStream out) throws IOException {
                try (InputStream in = new FileInputStream(file)) {
                    copyStream(in, out);
                }
            }
        };
    }

    @NonNull
    @Contract("_, _ -> new")
    public static StreamPart fromPath(@NotNull Path path, @Nullable String contentType) {
        return new StreamPart(path.getFileName().toString(), contentType) {
            @Override
            public long getContentLength() {
                try {
                    return Files.size(path);
                } catch (IOException e) {
                    return -1L;
                }
            }

            @Override
            public void writeTo(@NotNull OutputStream out) throws IOException {
                try (InputStream in = Files.newInputStream(path)) {
                    copyStream(in, out);
                }
            }
        };
    }

    @NonNull
    @Contract(value = "_, _, _, _ -> new", pure = true)
    public static StreamPart fromInputStream(
        @NotNull InputStream inputStream,
        @NotNull String fileName,
        @Nullable String contentType,
        long knownLength // Pasa -1L si no sabes cuánto pesa
    ) {
        return new StreamPart(fileName, contentType) {
            @Override
            public long getContentLength() {
                return knownLength;
            }

            @Override
            public void writeTo(@NotNull OutputStream out) throws IOException {
                try (inputStream) {
                    copyStream(inputStream, out);
                }
            }
        };
    }

    @NonNull
    @Contract(value = "_, _, _ -> new", pure = true)
    public static StreamPart fromBytes(
        byte @NotNull [] data,
        @NotNull String fileName,
        @Nullable String contentType
    ) {
        return new StreamPart(fileName, contentType) {
            @Override
            public long getContentLength() {
                return data.length;
            }

            @Override
            public void writeTo(@NotNull OutputStream out) throws IOException {
                try (InputStream in = new ByteArrayInputStream(data)) {
                    copyStream(in, out);
                }
            }
        };
    }

    @NonNull
    @Contract(value = "_, _, _ -> new", pure = true)
    public static StreamPart fromReader(
        @NotNull Reader reader,
        @NotNull String fileName,
        @Nullable String contentType
    ) {
        return new StreamPart(fileName, contentType != null ? contentType : "text/plain; charset=UTF-8") {
            @Override
            public void writeTo(@NotNull OutputStream out) throws IOException {
                char[] charBuffer = new char[4096];
                int    read;
                try (reader) {
                    while ((read = reader.read(charBuffer)) != -1) {
                        byte[] bytes = new String(charBuffer, 0, read).getBytes(StandardCharsets.UTF_8);
                        out.write(bytes);
                    }
                }
            }
        };
    }

    /**
     * Soporte nativo para Uris de Android (Storage Access Framework / Galería)
     */
    @NonNull
    public static StreamPart fromUri(
        @NotNull ContentResolver resolver,
        @NotNull Uri uri,
        @Nullable String fallbackFileName
    ) {
        String name = fallbackFileName != null ? fallbackFileName : "upload.bin";
        long   size = -1L;

        try (Cursor cursor = resolver.query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                int sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE);
                if (nameIdx != -1 && cursor.getString(nameIdx) != null) {
                    name = cursor.getString(nameIdx);
                }
                if (sizeIdx != -1 && !cursor.isNull(sizeIdx)) {
                    size = cursor.getLong(sizeIdx);
                }
            }
        }

        final long finalSize = size;
        String     mimeType  = resolver.getType(uri);

        return new StreamPart(name, mimeType) {
            @Override
            public long getContentLength() {
                return finalSize;
            }

            @Override
            public void writeTo(@NotNull OutputStream out) throws IOException {
                InputStream in = resolver.openInputStream(uri);
                if (in == null) {
                    throw new IOException("No se pudo abrir InputStream para la Uri: " + uri);
                }
                try (in) {
                    copyStream(in, out);
                }
            }
        };
    }

    private static void copyStream(@NonNull InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        int    bytesRead;
        while ((bytesRead = in.read(buffer)) != -1) {
            out.write(buffer, 0, bytesRead);
        }
    }
}