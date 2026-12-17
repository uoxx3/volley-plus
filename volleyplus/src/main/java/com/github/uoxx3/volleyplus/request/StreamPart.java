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

/**
 * A multipart file part whose contents can be written to an output stream without buffering
 * the entire part in memory.
 */
public abstract class StreamPart {
    private static final int BUFFER_SIZE = 8 << 10; // 8KiB
    private final String fileName;
    private final String contentType;

    /**
     * Creates a stream part with the given file name and media type.
     *
     * @param fileName    the file name sent in the multipart header
     * @param contentType the media type, or {@code null} to use {@code application/octet-stream}
     */
    protected StreamPart(@NotNull String fileName, @Nullable String contentType) {
        this.fileName = fileName;
        this.contentType = contentType != null ? contentType : "application/octet-stream";
    }

    /**
     * Returns the file name used in the multipart header.
     *
     * @return the part's file name
     */
    public @NotNull String getFileName() {
        return fileName;
    }

    /**
     * Returns the part's media type.
     *
     * @return the part's media type
     */
    public @NotNull String getContentType() {
        return contentType;
    }

    /**
     * Returns the exact size in bytes when known, or {@code -1} when it is unknown.
     *
     * @return the part size in bytes, or {@code -1} if unknown
     */
    public long getContentLength() {
        return -1L;
    }

    /**
     * Writes this part's bytes to the supplied stream without loading the entire part into memory.
     *
     * @param out the destination stream
     * @throws IOException if the part cannot be read or written
     */
    public abstract void writeTo(@NotNull OutputStream out) throws IOException;

    // =========================================================================
    // Factory methods for supported data sources
    // =========================================================================

    /**
     * Creates a part backed by a file.
     *
     * @param file        the file to stream
     * @param contentType the media type, or {@code null} for the default type
     * @return a stream part backed by {@code file}
     */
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

    /**
     * Creates a part backed by a file-system path.
     *
     * @param path        the path to stream
     * @param contentType the media type, or {@code null} for the default type
     * @return a stream part backed by {@code path}
     */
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

    /**
     * Creates a part backed by an input stream.
     *
     * @param inputStream the stream to consume when writing the part
     * @param fileName    the file name sent in the multipart header
     * @param contentType the media type, or {@code null} for the default type
     * @param knownLength the stream length in bytes, or {@code -1} if unknown
     * @return a stream part backed by {@code inputStream}
     */
    @NonNull
    @Contract(value = "_, _, _, _ -> new", pure = true)
    public static StreamPart fromInputStream(
        @NotNull InputStream inputStream,
        @NotNull String fileName,
        @Nullable String contentType,
        long knownLength // Use -1L when the stream length is unknown.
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

    /**
     * Creates a part backed by a byte array.
     *
     * @param data        the part contents
     * @param fileName    the file name sent in the multipart header
     * @param contentType the media type, or {@code null} for the default type
     * @return a stream part backed by {@code data}
     */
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

    /**
     * Creates a part containing a JSON payload encoded as UTF-8.
     *
     * @param jsonPayload the JSON text to upload
     * @param fileName    the file name sent in the multipart header
     * @return a stream part with the {@code application/json; charset=UTF-8} media type
     */
    @NonNull
    public static StreamPart fromJson(
        @NotNull String jsonPayload,
        @NotNull String fileName
    ) {
        byte[] bytes = jsonPayload.getBytes(StandardCharsets.UTF_8);
        return fromBytes(bytes, fileName, "application/json; charset=UTF-8");
    }

    /**
     * Creates a part backed by a character reader, encoded as UTF-8 when written.
     *
     * @param reader      the reader to consume when writing the part
     * @param fileName    the file name sent in the multipart header
     * @param contentType the media type, or {@code null} to use UTF-8 plain text
     * @return a stream part backed by {@code reader}
     */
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
                int read;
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
     * Creates a part backed by an Android URI, such as a Storage Access Framework or gallery URI.
     *
     * @param resolver         the content resolver used to query and open the URI
     * @param uri              the URI to stream
     * @param fallbackFileName the file name to use if the provider does not supply one
     * @return a stream part backed by {@code uri}
     */
    @NonNull
    public static StreamPart fromUri(
        @NotNull ContentResolver resolver,
        @NotNull Uri uri,
        @Nullable String fallbackFileName
    ) {
        String name = fallbackFileName != null ? fallbackFileName : "upload.bin";
        long size = -1L;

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
        String mimeType = resolver.getType(uri);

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
        int bytesRead;
        while ((bytesRead = in.read(buffer)) != -1) {
            out.write(buffer, 0, bytesRead);
        }
    }
}