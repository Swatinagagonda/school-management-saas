package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.TeacherDraft;
import com.schoolmanagement.ai.dto.AiDtos.TeacherDraftRequest;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.common.error.BusinessRuleException;
import com.schoolmanagement.homework.HomeworkService;
import com.schoolmanagement.homework.dto.HomeworkDtos.PostOption;
import org.springframework.stereotype.Service;

/**
 * Teacher drafts (owner, 2026-11-28): questions, MCQs with an answer key, homework and lesson plans.
 *
 * <p>Only the class, the subject and the topic are sent: the class and subject must be one the teacher teaches
 * this year (the same list as the Post homework form), and their names are looked up here. Nothing about a student
 * goes. The draft fills a box; the teacher edits it, then saves it into Homework or prints it.
 */
@Service
public class AiTeacherService {

    /** Plain text only: the draft goes into a homework box or onto paper. */
    private static final String PLAIN = " Write plain text only: no Markdown, no asterisks, no hash signs, no tables."
            + " Use simple English suited to the class. Do not mention AI.";

    private final AiService ai;
    private final HomeworkService homework;

    public AiTeacherService(AiService ai, HomeworkService homework) {
        this.ai = ai;
        this.homework = homework;
    }

    public TeacherDraft draft(TeacherDraftRequest request) {
        PostOption mine = homework.options().stream()
                .filter(o -> o.classId().equals(request.classId()) && o.subjectId().equals(request.subjectId()))
                .findFirst()
                .orElseThrow(() -> new BusinessRuleException("Choose a class and subject you teach"));
        String topic = request.topic().trim();
        int count = request.count() == null ? 10 : request.count();
        String what = "Class: %s. Subject: %s. Topic: %s.".formatted(mine.className(), mine.subjectName(), topic);
        AiFeature feature = switch (request.kind()) {
            case QUESTIONS -> AiFeature.QUESTIONS;
            case MCQ -> AiFeature.MCQ;
            case HOMEWORK -> AiFeature.HOMEWORK;
            case LESSON_PLAN -> AiFeature.LESSON_PLAN;
        };
        String text = ai.complete(feature, new AiRequest(system(request.kind(), count), what, 1500,
                sample(request.kind(), mine, topic, count)));
        return new TeacherDraft(request.kind(), mine.className(), mine.subjectName(), topic, text);
    }

    private static String system(TeacherDraftRequest.Kind kind, int count) {
        return switch (kind) {
            case QUESTIONS -> "You help a school teacher in India. Write %d numbered short-answer questions on the topic,"
                    .formatted(count) + " from easy to harder, each on its own line, with the marks in brackets." + PLAIN;
            case MCQ -> ("You help a school teacher in India. Write %d numbered multiple-choice questions on the topic,"
                    + " each with four options labelled (a) to (d) on their own lines and exactly one correct option."
                    + " After all the questions, write a line 'Answer key' and then one line per question, like '1. (b)'.")
                    .formatted(count) + PLAIN;
            case HOMEWORK -> "You help a school teacher in India. Write a short homework for one evening on the topic:"
                    + " two or three numbered tasks a student can do at home in about 30 minutes." + PLAIN;
            case LESSON_PLAN -> "You help a school teacher in India. Write a lesson plan for one 40-minute period on the"
                    + " topic, with these headings on their own lines: Aim, Materials, Introduction (5 minutes),"
                    + " Teaching (20 minutes), Activity (10 minutes), Check for understanding (5 minutes), Homework." + PLAIN;
        };
    }

    /** The sample answer when the school has no key yet: realistic in shape, clearly a sample. */
    private static String sample(TeacherDraftRequest.Kind kind, PostOption o, String topic, int count) {
        StringBuilder text = new StringBuilder("(Sample answer: add the school's AI key under AI in the menu for real drafts.)\n\n");
        switch (kind) {
            case QUESTIONS -> {
                for (int i = 1; i <= count; i++) {
                    text.append(i).append(". Question %d about %s. (2 marks)\n".formatted(i, topic));
                }
            }
            case MCQ -> {
                for (int i = 1; i <= count; i++) {
                    text.append(i).append(". Question %d about %s?\n(a) First option\n(b) Second option\n".formatted(i, topic))
                            .append("(c) Third option\n(d) Fourth option\n\n");
                }
                text.append("Answer key\n");
                for (int i = 1; i <= count; i++) {
                    text.append(i).append(". (").append("abcd".charAt((i - 1) % 4)).append(")\n");
                }
            }
            case HOMEWORK -> text.append("1. Read the textbook pages on ").append(topic).append(".\n")
                    .append("2. Write five lines on what you learnt.\n")
                    .append("3. Draw and label one diagram.\n");
            case LESSON_PLAN -> text.append("Aim: To understand ").append(topic).append(" (").append(o.className())
                    .append(", ").append(o.subjectName()).append(").\n")
                    .append("Materials: Textbook, board, chart.\n")
                    .append("Introduction (5 minutes): Ask what the class already knows.\n")
                    .append("Teaching (20 minutes): Explain the main ideas with examples.\n")
                    .append("Activity (10 minutes): Pairs answer three questions.\n")
                    .append("Check for understanding (5 minutes): Two quick questions.\n")
                    .append("Homework: Five lines on the topic.\n");
        }
        return text.toString().trim();
    }
}
