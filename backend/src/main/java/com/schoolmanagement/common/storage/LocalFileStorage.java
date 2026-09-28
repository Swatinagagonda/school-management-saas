package com.schoolmanagement.common.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Files in a folder on the server's own disk.
 *
 * <p>Fine for one server; a deployment with several needs shared storage, and
 * that is the S3 adapter's job. The folder is outside the web root and nothing
 * here is served directly -- every read goes through an authenticated
 * endpoint that checks the school first.
 */
@Component
public class LocalFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(LocalFileStorage.class);

    /** schools/{id}/{folder}/{uuid}.{ext} -- nothing a caller could steer elsewhere. */
    private static final Pattern KEY = Pattern.compile(
            "^schools/(\\d+)/[a-z]+/[0-9a-f-]{36}\\.[a-z]{3,4}$");
    private static final Pattern WORD = Pattern.compile("^[a-z]{1,20}$");

    private final Path root;

    public LocalFileStorage(@Value("${app.storage.local-dir}") String rootDir) {
        this.root = Path.of(rootDir).toAbsolutePath().normalize();
    }

    @Override
    public String store(Long schoolId, String folder, String extension, byte[] content) {
        if (schoolId == null || !WORD.matcher(folder).matches() || !WORD.matcher(extension).matches()) {
            throw new IllegalArgumentException("Invalid storage location");
        }
        String key = "schools/%d/%s/%s.%s".formatted(schoolId, folder, UUID.randomUUID(), extension);
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not store the file", e);
        }
        return key;
    }

    @Override
    public Optional<byte[]> read(Long schoolId, String key) {
        if (!ownedBy(schoolId, key)) {
            return Optional.empty();
        }
        Path file = resolve(key);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(file));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the file", e);
        }
    }

    @Override
    public void delete(Long schoolId, String key) {
        if (!ownedBy(schoolId, key)) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException e) {
            // A leftover file costs disk space, not correctness; never fail
            // the user's action over it.
            log.warn("Could not delete stored file {}", key, e);
        }
    }

    private boolean ownedBy(Long schoolId, String key) {
        var matcher = key == null ? null : KEY.matcher(key);
        return matcher != null && matcher.matches() && matcher.group(1).equals(String.valueOf(schoolId));
    }

    /** Resolves inside the root, refusing anything that would land outside it. */
    private Path resolve(String key) {
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalArgumentException("Invalid storage key");
        }
        return path;
    }
}
