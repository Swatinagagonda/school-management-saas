package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.people.hiring.HiringService.CandidateDetail;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * A candidate's resume (owner, 2026-12-16, V88): one file, a PDF or a Word document (.docx only; never the old .doc),
 * up to 5 MB. The type comes from the file's own bytes, never its name. It is only ever downloaded, as an attachment
 * with a cleaned name, by someone with hiring:manage; nothing serves it publicly. The file lives under the school's own storage folder and goes
 * when the candidate is deleted (by hand or under the 12-month rule) or the resume is replaced or removed.
 */
@Service
public class HiringResumeService {

    public static final int MAX_BYTES = 5 * 1024 * 1024;

    static final String PDF = "application/pdf";
    static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final Map<String, String> EXTENSIONS = Map.of(PDF, "pdf", DOCX, "docx");

    /** A checked file, ready to store. */
    public record Checked(String fileName, String contentType, byte[] bytes) {
    }

    private final HiringService hiring;
    private final CandidateRepository candidates;
    private final FileStorage storage;
    private final StoredFiles files;

    public HiringResumeService(HiringService hiring, CandidateRepository candidates, FileStorage storage, StoredFiles files) {
        this.hiring = hiring;
        this.candidates = candidates;
        this.storage = storage;
        this.files = files;
    }

    @Transactional
    public CandidateDetail attach(UUID candidateId, String fileName, byte[] bytes) {
        Candidate c = hiring.findCandidate(candidateId);
        if (c.getStage() == HiringStage.JOINED) {
            throw new BusinessRuleException(c.fullName() + " has joined; keep their papers on the staff record instead.");
        }
        store(c, check(fileName, bytes));
        candidates.saveAndFlush(c);
        return hiring.detailOf(c);
    }

    /** Stores a checked file as the candidate's resume; the old file goes once this is committed. */
    void store(Candidate c, Checked file) {
        Long schoolId = TenantContext.require();
        String key = storage.store(schoolId, "hiringresume", EXTENSIONS.get(file.contentType()), file.bytes());
        String old = c.attachResume(key, file.fileName(), file.contentType(), file.bytes().length);
        files.replaced(schoolId, key, old);
    }

    @Transactional
    public CandidateDetail remove(UUID candidateId) {
        Candidate c = hiring.findCandidate(candidateId);
        String old = c.removeResume();
        if (old != null) {
            candidates.saveAndFlush(c);
            files.removed(TenantContext.require(), old);
        }
        return hiring.detailOf(c);
    }

    @Transactional(readOnly = true)
    public Checked file(UUID candidateId) {
        Candidate c = hiring.findCandidate(candidateId);
        if (c.getResumeKey() == null) {
            throw new ResourceNotFoundException(c.fullName() + " has no resume.");
        }
        byte[] bytes = storage.read(TenantContext.require(), c.getResumeKey())
                .orElseThrow(() -> new ResourceNotFoundException("The resume file is missing; upload it again."));
        return new Checked(c.getResumeName(), c.getResumeType(), bytes);
    }

    /** Always a download (an attachment), never shown in the browser; private, never cached, not sniffed. */
    public static ResponseEntity<byte[]> send(Checked file) {
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(file.bytes());
    }

    /** Size and type checked from the bytes; the name kept without folders. */
    public static Checked check(String fileName, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw new BusinessRuleException("The resume file is empty.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BusinessRuleException("A resume can be at most 5 MB.");
        }
        String type = detect(bytes).orElseThrow(() ->
                new BusinessRuleException("A resume must be a PDF or a Word file (.docx)."));
        return new Checked(cleanName(fileName, type), type, bytes);
    }

    static Optional<String> detect(byte[] b) {
        if (b.length >= 5 && b[0] == '%' && b[1] == 'P' && b[2] == 'D' && b[3] == 'F' && b[4] == '-') {
            return Optional.of(PDF);
        }
        // Word (.docx): a zip holding word/document.xml.
        if (b.length >= 4 && b[0] == 'P' && b[1] == 'K' && b[2] == 3 && b[3] == 4 && isDocx(b)) {
            return Optional.of(DOCX);
        }
        return Optional.empty();
    }

    /**
     * The zip's file names are stored as plain text, so "word/document.xml" is looked for directly: nothing is
     * unpacked, so a crafted zip costs no more than reading it once.
     */
    private static boolean isDocx(byte[] bytes) {
        byte[] name = "word/document.xml".getBytes(StandardCharsets.US_ASCII);
        outer:
        for (int i = 0; i <= bytes.length - name.length; i++) {
            for (int j = 0; j < name.length; j++) {
                if (bytes[i + j] != name[j]) {
                    continue outer;
                }
            }
            return true;
        }
        return false;
    }

    private static String cleanName(String fileName, String type) {
        // No folders, no control characters, nothing but letters, digits, spaces and . _ - ( ); and the right ending.
        String name = fileName == null ? "" : fileName.replaceAll(".*[\\\\/]", "");
        name = name.replaceAll("\\.[A-Za-z0-9]{1,5}$", "").replaceAll("[^\\p{L}\\p{M}\\p{N} ._()-]", "").replaceAll("\\s+", " ").strip();
        if (name.isEmpty() || name.chars().allMatch(ch -> ch == '.')) {
            name = "Resume";
        }
        if (name.length() > 150) {
            name = name.substring(0, 150).strip();
        }
        return name + "." + EXTENSIONS.get(type);
    }
}
