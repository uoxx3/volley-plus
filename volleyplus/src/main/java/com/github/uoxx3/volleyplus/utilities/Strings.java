package com.github.uoxx3.volleyplus.utilities;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

/**
 * Helpers for converting strings to bytes and measuring their encoded sizes.
 */
public class Strings {

    /**
     * Encodes a string using the given charset, defaulting to UTF-8.
     *
     * @param content the string to encode
     * @param charset the charset to use, or {@code null} for UTF-8
     * @return the encoded bytes
     */
    public static byte[] bytes(@NotNull String content, @Nullable Charset charset) {
        charset = charset == null ?
            StandardCharsets.UTF_8 :
            charset;
        return content.getBytes(charset);
    }

    /**
     * Encodes a string as UTF-8.
     *
     * @param content the string to encode
     * @return the UTF-8 encoded bytes
     */
    public static byte[] bytes(@NotNull String content) {
        return bytes(content, null);
    }

    /**
     * Concatenates strings and encodes the result using the given charset, defaulting to UTF-8.
     *
     * @param charset the charset to use, or {@code null} for UTF-8
     * @param content the strings to concatenate and encode
     * @return the encoded bytes
     */
    public static byte[] bytesMultiple(@Nullable Charset charset, String @NotNull ... content) {
        StringBuilder buffer = new StringBuilder();
        for (String item : content) {
            buffer.append(item);
        }

        return bytes(buffer.toString(), charset);
    }

    /**
     * Concatenates strings and encodes the result as UTF-8.
     *
     * @param content the strings to concatenate and encode
     * @return the UTF-8 encoded bytes
     */
    public static byte[] bytesMultiple(String @NotNull ... content) {
        return bytesMultiple(null, content);
    }

    /**
     * Returns the encoded byte size of a string using the given charset, defaulting to UTF-8.
     *
     * @param content the string to measure
     * @param charset the charset to use, or {@code null} for UTF-8
     * @return the encoded size in bytes
     */
    public static int stringByteSize(
        @NotNull String content,
        @Nullable Charset charset
    ) {
        charset = charset != null ?
            charset :
            StandardCharsets.UTF_8;

        return content.getBytes(charset).length;
    }

    /**
     * Returns the UTF-8 byte size of a string.
     *
     * @param content the string to measure
     * @return the encoded size in bytes
     */
    public static int stringByteSize(@NotNull String content) {
        return stringByteSize(content, null);
    }

    /**
     * Returns the total encoded byte size of multiple strings using the given charset,
     * defaulting to UTF-8.
     *
     * @param charset the charset to use, or {@code null} for UTF-8
     * @param content the strings to measure
     * @return the sum of their encoded sizes in bytes
     */
    public static long stringByteSizeMultiple(
        @Nullable Charset charset,
        String @NotNull ... content
    ) {
        long result = 0L;
        for (String item : content) {
            result += stringByteSize(item, charset);
        }

        return result;
    }

    /**
     * Returns the total UTF-8 byte size of multiple strings.
     *
     * @param content the strings to measure
     * @return the sum of their encoded sizes in bytes
     */
    public static long stringByteSizeMultiple(
        String @NotNull ... content
    ) {
        return stringByteSizeMultiple(null, content);
    }

}
