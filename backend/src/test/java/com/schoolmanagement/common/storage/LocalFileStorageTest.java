package com.schoolmanagement.common.storage;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The disk adapter's own guarantees, without Spring. */
@DisplayName("Local file storage")
class LocalFileStorageTest {

    @TempDir
    Path root;

    @Test
    @DisplayName("a stored file reads back for its own school")
    void roundTrips() {
        var storage = new LocalFileStorage(root.toString());
        String key = storage.store(7L, "logo", "png", new byte[]{1, 2, 3});

        assertThat(key).startsWith("schools/7/logo/").endsWith(".png");
        assertThat(storage.read(7L, key)).contains(new byte[]{1, 2, 3});
    }

    @Test
    @DisplayName("another school cannot read or delete it, even with the exact key")
    void keysAreBoundToTheirSchool() {
        var storage = new LocalFileStorage(root.toString());
        String key = storage.store(7L, "logo", "png", new byte[]{1});

        assertThat(storage.read(8L, key)).isEmpty();
        storage.delete(8L, key);
        assertThat(storage.read(7L, key)).isPresent();
    }

    @Test
    @DisplayName("a key that tries to leave the folder is never followed")
    void refusesTraversal() {
        var storage = new LocalFileStorage(root.toString());

        assertThat(storage.read(7L, "schools/7/logo/../../../etc/passwd")).isEmpty();
        assertThat(storage.read(7L, "../outside.png")).isEmpty();
        assertThatThrownBy(() -> storage.store(7L, "../x", "png", new byte[]{1}))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> storage.store(7L, "logo", "p/ng", new byte[]{1}))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("image types are recognised by content, and SVG is not an image here")
    void detectsImageTypes() {
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n', 0, 0, 0, 0};
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0, 0, 0, 0, 0, 0, 0, 0, 0};
        byte[] webp = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P'};
        byte[] svg = "<svg><script/></svg>".getBytes();

        assertThat(ImageType.detect(png)).contains(ImageType.PNG);
        assertThat(ImageType.detect(jpeg)).contains(ImageType.JPEG);
        assertThat(ImageType.detect(webp)).contains(ImageType.WEBP);
        assertThat(ImageType.detect(svg)).isEmpty();
        assertThat(ImageType.detect(new byte[3])).isEmpty();
    }
}
