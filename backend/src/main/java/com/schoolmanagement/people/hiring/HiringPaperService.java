package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.common.storage.FileStorage;
import com.schoolmanagement.common.storage.ImageType;
import com.schoolmanagement.common.storage.StoredFiles;
import com.schoolmanagement.tenant.TenantContext;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Uploaded question papers (owner, 2026-12-17, V90): per post, a title and a file: a PDF, a Word .docx, or a JPG/PNG
 * photo of a paper, up to 10 MB, its type checked from its own bytes. At most {@value #MAX_PER_POST} a post. The file
 * lives under the school's own folder, is only ever downloaded (as an attachment with a cleaned name) by someone with
 * hiring:manage, and goes when the paper is removed.
 */
@Service
public class HiringPaperService {

    public static final int MAX_BYTES = 10 * 1024 * 1024;
    public static final int MAX_PER_POST = 50;
    private static final Map<String, String> EXTENSIONS = Map.of(
            HiringResumeService.PDF, "pdf", HiringResumeService.DOCX, "docx", "image/jpeg", "jpg", "image/png", "png");

    public record PaperView(UUID id, String post, String title, String fileName, String contentType, int size,
                            Instant uploadedAt, long version) {
    }

    private final HiringQuestionPaperRepository papers;
    private final HiringQuestionRepository questions;
    private final FileStorage storage;
    private final StoredFiles files;

    public HiringPaperService(HiringQuestionPaperRepository papers, HiringQuestionRepository questions,
                              FileStorage storage, StoredFiles files) {
        this.papers = papers;
        this.questions = questions;
        this.storage = storage;
        this.files = files;
    }

    @Transactional(readOnly = true)
    public List<PaperView> list(String post) {
        String clean = HiringQuestionService.clean(post);
        return clean == null ? List.of() : papers.findByPost(clean).stream().map(HiringPaperService::view).toList();
    }

    @Transactional
    public PaperView upload(String post, String title, String fileName, byte[] bytes) {
        String cleanPost = HiringQuestionService.clean(post);
        if (cleanPost == null) {
            throw new BusinessRuleException("Say which post the paper is for.");
        }
        if (cleanPost.length() > 100) {
            throw new BusinessRuleException("A post's name can be at most 100 characters.");
        }
        String cleanTitle = HiringQuestionService.clean(title);
        if (cleanTitle == null) {
            throw new BusinessRuleException("Give the paper a title, such as Written test, Set A.");
        }
        if (cleanTitle.length() > 120) {
            throw new BusinessRuleException("A title can be at most 120 characters.");
        }
        if (bytes == null || bytes.length == 0) {
            throw new BusinessRuleException("Choose the file of the question paper.");
        }
        if (bytes.length > MAX_BYTES) {
            throw new BusinessRuleException("A question paper can be at most 10 MB.");
        }
        String type = detect(bytes).orElseThrow(() ->
                new BusinessRuleException("A question paper must be a PDF, a Word file (.docx), or a JPG or PNG photo."));
        Long schoolId = TenantContext.require();
        questions.lockPost(schoolId, "paper:" + HiringQuestionService.key(cleanPost));
        if (papers.countByPost(cleanPost) >= MAX_PER_POST) {
            throw new BusinessRuleException(cleanPost + " already has " + MAX_PER_POST + " question papers, the most a post can have.");
        }
        // The post's first spelling, as in the question bank.
        String spelling = papers.findByPost(cleanPost).stream().reduce((a, b) -> b).map(HiringQuestionPaper::getPost)
                .orElseGet(() -> questions.findByPost(cleanPost).stream().findFirst().map(HiringQuestion::getPost).orElse(cleanPost));
        String key = storage.store(schoolId, "hiringpaper", EXTENSIONS.get(type), bytes);
        files.replaced(schoolId, key, null);
        HiringQuestionPaper paper = papers.saveAndFlush(new HiringQuestionPaper(spelling, cleanTitle, key,
                cleanName(fileName, type), type, bytes.length));
        return view(paper);
    }

    @Transactional
    public void remove(UUID id, Long version) {
        HiringQuestionPaper paper = find(id);
        if (version == null || !version.equals(paper.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(HiringQuestionPaper.class, id);
        }
        papers.delete(paper);
        papers.flush();
        files.removed(TenantContext.require(), paper.getFileKey());
    }

    @Transactional(readOnly = true)
    public HiringResumeService.Checked file(UUID id) {
        HiringQuestionPaper paper = find(id);
        byte[] bytes = storage.read(TenantContext.require(), paper.getFileKey())
                .orElseThrow(() -> new ResourceNotFoundException("The paper's file is missing; upload it again."));
        return new HiringResumeService.Checked(paper.getFileName(), paper.getFileType(), bytes);
    }

    private HiringQuestionPaper find(UUID id) {
        return papers.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Question paper", id));
    }

    /** PDF or .docx (as resumes), or a JPEG or PNG photo; nothing else (no WebP, no old .doc). */
    static Optional<String> detect(byte[] bytes) {
        Optional<String> document = HiringResumeService.detect(bytes);
        if (document.isPresent()) {
            return document;
        }
        return ImageType.detect(bytes).filter(t -> t != ImageType.WEBP).map(ImageType::contentType);
    }

    private static String cleanName(String fileName, String type) {
        String name = fileName == null ? "" : fileName.replaceAll(".*[\\\\/]", "");
        name = name.replaceAll("\\.[A-Za-z0-9]{1,5}$", "").replaceAll("[^\\p{L}\\p{M}\\p{N} ._()-]", "")
                .replaceAll("\\s+", " ").strip();
        if (name.isEmpty() || name.chars().allMatch(ch -> ch == '.')) {
            name = "Question paper";
        }
        if (name.length() > 150) {
            name = name.substring(0, 150).strip();
        }
        return name + "." + EXTENSIONS.get(type);
    }

    private static PaperView view(HiringQuestionPaper p) {
        return new PaperView(p.getUuid(), p.getPost(), p.getTitle(), p.getFileName(), p.getFileType(), p.getFileSize(),
                p.getCreatedAt(), p.getVersion() == null ? 0 : p.getVersion());
    }
}
