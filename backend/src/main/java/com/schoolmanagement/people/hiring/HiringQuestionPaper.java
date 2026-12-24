package com.schoolmanagement.people.hiring;

import com.schoolmanagement.tenant.TenantAware;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.util.UUID;

/** A ready question paper the school uploaded for a post (owner, 2026-12-17, V90). Never about a candidate. */
@Entity
@Table(name = "hiring_question_papers")
public class HiringQuestionPaper extends TenantAware {

    @Column(name = "uuid", nullable = false, unique = true, updatable = false)
    private UUID uuid = UUID.randomUUID();

    @Column(name = "post", nullable = false, length = 100, updatable = false)
    private String post;

    @Column(name = "title", nullable = false, length = 120)
    private String title;

    @Column(name = "file_key", nullable = false, length = 300, updatable = false)
    private String fileKey;

    @Column(name = "file_name", nullable = false, length = 200, updatable = false)
    private String fileName;

    @Column(name = "file_type", nullable = false, length = 100, updatable = false)
    private String fileType;

    @Column(name = "file_size", nullable = false, updatable = false)
    private int fileSize;

    protected HiringQuestionPaper() {
    }

    public HiringQuestionPaper(String post, String title, String fileKey, String fileName, String fileType, int fileSize) {
        this.post = post;
        this.title = title;
        this.fileKey = fileKey;
        this.fileName = fileName;
        this.fileType = fileType;
        this.fileSize = fileSize;
    }

    public UUID getUuid() {
        return uuid;
    }

    public String getPost() {
        return post;
    }

    public String getTitle() {
        return title;
    }

    public String getFileKey() {
        return fileKey;
    }

    public String getFileName() {
        return fileName;
    }

    public String getFileType() {
        return fileType;
    }

    public int getFileSize() {
        return fileSize;
    }
}
