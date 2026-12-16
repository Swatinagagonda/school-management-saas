package com.schoolmanagement.people.hiring;

import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.common.error.ResourceNotFoundException;
import com.schoolmanagement.tenant.TenantContext;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * The interview question bank, step Q1 (owner, 2026-12-16): questions per post, added, changed and removed one by
 * one. A post is the same words as a candidate's "Applied for", matched ignoring capitals and extra spaces. A question
 * appears once per post; at most {@value #MAX_PER_POST} per post. Every change carries the version the person saw.
 */
@Service
public class HiringQuestionService {

    /** Owner, 2026-12-16. */
    public static final int MAX_PER_POST = 300;

    public record QuestionRequest(
            @NotBlank(message = "Say which post the question is for") @Size(max = 100) String post,
            @NotBlank(message = "Write the question") @Size(max = 1000, message = "The question can be at most 1000 characters") String question,
            @NotNull(message = "Give the marks")
            @DecimalMin(value = "0.01", message = "The marks must be more than zero")
            @DecimalMax(value = "100", message = "The marks can be at most 100")
            @Digits(integer = 3, fraction = 2, message = "Give the marks with at most two decimal places") BigDecimal marks,
            @Size(max = 2000, message = "The answer key can be at most 2000 characters") String answerKey,
            /** The version the person saw; needed for a change, not for a new question. */
            Long version) {
    }

    public record QuestionView(UUID id, String post, String question, BigDecimal marks, String answerKey, long version) {
    }

    public record PostView(String post, long questions) {
    }

    private final HiringQuestionRepository questions;

    public HiringQuestionService(HiringQuestionRepository questions) {
        this.questions = questions;
    }

    /** Every post with questions, and every post candidates applied for, A to Z, once each. */
    @Transactional(readOnly = true)
    public List<PostView> posts() {
        Map<String, PostView> byKey = new LinkedHashMap<>();
        for (Object[] row : questions.countPerPost()) {
            String post = (String) row[0];
            long count = ((Number) row[1]).longValue();
            byKey.merge(key(post), new PostView(post, count), (a, b) -> new PostView(a.post(), a.questions() + b.questions()));
        }
        for (String post : questions.candidatePosts()) {
            String clean = clean(post);
            if (clean != null) {
                byKey.putIfAbsent(key(clean), new PostView(clean, 0));
            }
        }
        List<PostView> all = new ArrayList<>(byKey.values());
        all.sort(Comparator.comparing(p -> p.post().toLowerCase(Locale.ROOT)));
        return all;
    }

    @Transactional(readOnly = true)
    public List<QuestionView> list(String post) {
        String clean = clean(post);
        if (clean == null) {
            return List.of();
        }
        return questions.findByPost(clean).stream().map(HiringQuestionService::view).toList();
    }

    @Transactional
    public QuestionView add(QuestionRequest request) {
        String post = clean(request.post());
        if (post == null) {
            throw new BusinessRuleException("Say which post the question is for.");
        }
        questions.lockPost(TenantContext.require(), key(post));
        List<HiringQuestion> existing = questions.findByPost(post);
        if (!existing.isEmpty()) {
            post = existing.getFirst().getPost();  // keep the post's first spelling
        }
        if (existing.size() >= MAX_PER_POST) {
            throw new BusinessRuleException(post + " already has " + MAX_PER_POST + " questions, the most a post can have.");
        }
        String question = text(request.question());
        notRepeated(post, question, -1);
        HiringQuestion q = new HiringQuestion(post);
        q.describe(question, request.marks(), text(request.answerKey()));
        return view(questions.saveAndFlush(q));
    }

    @Transactional
    public QuestionView update(UUID id, QuestionRequest request) {
        HiringQuestion q = find(id);
        sameVersion(q, request.version());
        String question = text(request.question());
        notRepeated(q.getPost(), question, q.getId());
        q.describe(question, request.marks(), text(request.answerKey()));
        return view(questions.saveAndFlush(q));
    }

    @Transactional
    public void delete(UUID id, Long version) {
        HiringQuestion q = find(id);
        sameVersion(q, version);
        questions.delete(q);
        questions.flush();
    }

    // =====================================================================

    private void notRepeated(String post, String question, long exceptId) {
        if (question == null) {
            throw new BusinessRuleException("Write the question.");
        }
        if (questions.countSame(key(post), key(question), exceptId) > 0) {
            throw new BusinessRuleException("This question is already in the bank for " + post + ".");
        }
    }

    private HiringQuestion find(UUID id) {
        return questions.findByUuid(id).orElseThrow(() -> ResourceNotFoundException.of("Question", id));
    }

    /** The version the person saw must still be the question's; else nothing is saved and they reload. */
    private static void sameVersion(HiringQuestion q, Long seen) {
        if (seen == null || !seen.equals(q.getVersion())) {
            throw new ObjectOptimisticLockingFailureException(HiringQuestion.class, q.getUuid());
        }
    }

    /** Trimmed, with runs of spaces made one; null when nothing is left. */
    static String clean(String text) {
        if (text == null) {
            return null;
        }
        String s = text.strip().replaceAll("\\s+", " ");
        return s.isEmpty() ? null : s;
    }

    /**
     * A question or answer key as typed, with its line breaks kept (owner, 2026-12-16): each line trimmed, runs of
     * spaces made one, at most one empty line in a row; null when nothing is left.
     */
    static String text(String typed) {
        if (typed == null) {
            return null;
        }
        String s = typed.replace("\r\n", "\n").replace('\r', '\n').lines()
                .map(line -> line.strip().replaceAll("[ \\t\\x0B\\f]+", " "))
                .collect(java.util.stream.Collectors.joining("\n"))
                .replaceAll("\n{3,}", "\n\n")
                .strip();
        return s.isEmpty() ? null : s;
    }

    /** What makes two posts or two questions the same: capitals and extra spaces ignored. */
    static String key(String text) {
        String s = clean(text);
        return s == null ? "" : s.toLowerCase(Locale.ROOT);
    }

    private static QuestionView view(HiringQuestion q) {
        return new QuestionView(q.getUuid(), q.getPost(), q.getQuestion(), q.getMarks(), q.getAnswerKey(), q.getVersion());
    }
}
