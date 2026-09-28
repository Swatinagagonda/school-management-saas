package com.schoolmanagement.common.storage;

import java.util.Optional;

/**
 * Where uploaded files live.
 *
 * <p>An interface so the first adapter (a folder on the server's disk) can be
 * swapped for object storage such as S3 without touching the services that
 * store logos and, later, photos and documents.
 *
 * <p>Keys are opaque to callers. They always begin with the owning school, so
 * no adapter can serve one school's file under another school's key, and a
 * caller never builds a path from user input.
 */
public interface FileStorage {

    /**
     * Stores a file and returns its key.
     *
     * @param schoolId  the owning school; part of the key
     * @param folder    a fixed, code-supplied folder name such as "logo"
     * @param extension without the dot, from the validated file type
     */
    String store(Long schoolId, String folder, String extension, byte[] content);

    /** The file's bytes, or empty if it does not exist (or the key is not this school's). */
    Optional<byte[]> read(Long schoolId, String key);

    /** Removes a file. Missing files are ignored: the goal state is already reached. */
    void delete(Long schoolId, String key);
}
