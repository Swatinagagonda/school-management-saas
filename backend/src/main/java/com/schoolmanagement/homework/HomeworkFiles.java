package com.schoolmanagement.homework;

import com.schoolmanagement.homework.dto.HomeworkDtos.FileContent;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.nio.charset.StandardCharsets;

/** Sends a homework attachment: shown in the browser (a PDF opens, a photo shows), private, never cached. */
public final class HomeworkFiles {

    private HomeworkFiles() {
    }

    public static ResponseEntity<byte[]> send(FileContent content) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(content.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(content.bytes());
    }
}
