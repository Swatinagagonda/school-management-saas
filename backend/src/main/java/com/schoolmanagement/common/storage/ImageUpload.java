package com.schoolmanagement.common.storage;

import com.schoolmanagement.common.error.BusinessRuleException;

/**
 * The one set of rules for an uploaded picture: a logo, a student's photo.
 *
 * <p>2 MB, and PNG, JPEG or WebP decided by the file's own bytes -- never by
 * its name or the type the browser claimed.
 */
public final class ImageUpload {

    /** Big enough for a crisp print; small enough to load instantly. */
    public static final int MAX_BYTES = 2 * 1024 * 1024;

    private ImageUpload() {
    }

    /**
     * @param what how the message names it: "logo", "photo"
     * @return the type the bytes really are
     */
    public static ImageType check(byte[] content, String what) {
        if (content == null || content.length == 0) {
            throw new BusinessRuleException("Choose an image to upload");
        }
        if (content.length > MAX_BYTES) {
            throw new BusinessRuleException("The %s must be 2 MB or smaller".formatted(what));
        }
        return ImageType.detect(content)
                .orElseThrow(() -> new BusinessRuleException(
                        "The %s must be a PNG, JPEG or WebP image".formatted(what)));
    }

    /**
     * Where a client fetches a stored image: the API path plus a version that
     * changes with every upload, so a cached old picture is never shown. Never
     * the storage key itself.
     */
    public static String apiPath(String basePath, String storageKey) {
        if (storageKey == null || storageKey.lastIndexOf('/') < 0 || storageKey.lastIndexOf('.') < 0) {
            return null;
        }
        String version = storageKey.substring(storageKey.lastIndexOf('/') + 1, storageKey.lastIndexOf('.'));
        return basePath + "?v=" + version;
    }
}
