package com.schoolmanagement.ai;

import com.schoolmanagement.ai.dto.AiDtos.AiHelpAnswer;
import com.schoolmanagement.ai.provider.AiRequest;
import com.schoolmanagement.help.HelpGuide;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Help answers (owner, 2026-11-07): the question and the few guide entries
 * that match it go to the AI, which may answer only from them. When nothing
 * in the guide matches, the AI is not asked at all -- no request is used.
 */
@Service
public class AiHelpService {

    static final String NOT_IN_GUIDE = "NOT_IN_GUIDE";
    private static final int ENTRIES_SENT = 4;

    private final AiService ai;
    private final HelpGuide guide;

    public AiHelpService(AiService ai, HelpGuide guide) {
        this.ai = ai;
        this.guide = guide;
    }

    public AiHelpAnswer answer(String question) {
        List<HelpGuide.Entry> matches = guide.search(question, ENTRIES_SENT);
        if (matches.isEmpty()) {
            return new AiHelpAnswer(false, null, List.of());
        }
        StringBuilder system = new StringBuilder("""
                You answer questions about using a school management app, only from the guide entries below.
                If the entries do not answer the question, reply with exactly: %s
                Otherwise answer in at most 80 words, as short numbered steps in plain text, naming menus and
                buttons exactly as the entries do. Do not add anything that is not in the entries.

                Guide entries:
                """.formatted(NOT_IN_GUIDE));
        for (HelpGuide.Entry e : matches) {
            system.append("\n## ").append(e.title()).append(" (").append(e.area()).append(")\n")
                    .append(e.text()).append('\n');
        }
        HelpGuide.Entry first = matches.getFirst();
        String reply = ai.complete(AiFeature.HELP, new AiRequest(system.toString(), question.strip(), true, 300,
                first.area() + ": " + first.text()));
        List<AiHelpAnswer.Source> sources = matches.stream()
                .map(e -> new AiHelpAnswer.Source(e.id(), e.title(), e.area()))
                .toList();
        if (reply.contains(NOT_IN_GUIDE)) {
            return new AiHelpAnswer(false, null, sources);
        }
        return new AiHelpAnswer(true, reply.strip(), sources);
    }
}
