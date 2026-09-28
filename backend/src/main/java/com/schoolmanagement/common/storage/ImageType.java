package com.schoolmanagement.common.storage;

import java.util.Arrays;
import java.util.Optional;

/**
 * The image formats the school may upload, recognised by their content.
 *
 * <p>The file name and the browser's declared type are both whatever the
 * sender chose, so neither is trusted: a file is a PNG only if it starts the
 * way every PNG starts. SVG is deliberately absent -- it is a document that
 * can carry script, not a picture.
 */
public enum ImageType {

    PNG("image/png", "png"),
    JPEG("image/jpeg", "jpg"),
    WEBP("image/webp", "webp");

    private static final byte[] PNG_SIGNATURE = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'};

    private final String contentType;
    private final String extension;

    ImageType(String contentType, String extension) {
        this.contentType = contentType;
        this.extension = extension;
    }

    public String contentType() {
        return contentType;
    }

    public String extension() {
        return extension;
    }

    /** The format these bytes actually are, or empty if not one we accept. */
    public static Optional<ImageType> detect(byte[] content) {
        if (content == null || content.length < 12) {
            return Optional.empty();
        }
        if (Arrays.equals(content, 0, 8, PNG_SIGNATURE, 0, 8)) {
            return Optional.of(PNG);
        }
        if ((content[0] & 0xFF) == 0xFF && (content[1] & 0xFF) == 0xD8 && (content[2] & 0xFF) == 0xFF) {
            return Optional.of(JPEG);
        }
        if (content[0] == 'R' && content[1] == 'I' && content[2] == 'F' && content[3] == 'F'
                && content[8] == 'W' && content[9] == 'E' && content[10] == 'B' && content[11] == 'P') {
            return Optional.of(WEBP);
        }
        return Optional.empty();
    }

    /** The type a stored key was saved as, from the extension this code wrote. */
    public static Optional<ImageType> fromKey(String key) {
        return Arrays.stream(values()).filter(t -> key != null && key.endsWith("." + t.extension)).findFirst();
    }
}
