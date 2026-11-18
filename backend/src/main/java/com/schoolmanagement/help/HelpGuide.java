package com.schoolmanagement.help;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The app's own guide (owner, 2026-11-07): short how-to entries, in
 * {@code help/guide.json}. The Help page lists and searches them, and the AI
 * answers questions from them alone -- the same text for every school, with
 * nothing about any school or person in it.
 */
@Component
public class HelpGuide {

    /** One how-to. {@code area} is where it is in the menu. */
    public record Entry(String id, String title, String area, String text, List<String> keywords) {
    }

    private static final Set<String> SMALL_WORDS = Set.of(
            "a", "an", "the", "to", "of", "in", "on", "for", "and", "or", "is", "it", "i", "do", "how", "can",
            "what", "where", "my", "me", "we", "you", "with", "from", "this", "that", "be", "are", "does");

    private final List<Entry> entries;

    public HelpGuide() {
        this.entries = load();
    }

    public List<Entry> entries() {
        return entries;
    }

    /**
     * The entries that best match a question, most likely first; empty when
     * nothing matches. A plain word match: a title or keyword hit counts more
     * than a word in the text.
     */
    public List<Entry> search(String question, int limit) {
        Set<String> words = words(question);
        if (words.isEmpty()) {
            return List.of();
        }
        record Scored(Entry entry, int score) {
        }
        List<Scored> scored = new ArrayList<>();
        for (Entry entry : entries) {
            Set<String> title = words(entry.title());
            Set<String> keys = words(String.join(" ", entry.keywords()));
            Set<String> text = words(entry.text() + " " + entry.area());
            int score = 0;
            for (String word : words) {
                if (title.contains(word)) {
                    score += 3;
                }
                if (keys.contains(word)) {
                    score += 3;
                }
                if (text.contains(word)) {
                    score += 1;
                }
            }
            if (score > 0) {
                scored.add(new Scored(entry, score));
            }
        }
        return scored.stream()
                .sorted(Comparator.comparingInt(Scored::score).reversed())
                .limit(limit)
                .map(Scored::entry)
                .toList();
    }

    /** Lower-case words, small words dropped, a plural "s" taken off. */
    static Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        if (text == null) {
            return out;
        }
        for (String raw : text.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (raw.length() < 2 || SMALL_WORDS.contains(raw)) {
                continue;
            }
            out.add(raw.length() > 3 && raw.endsWith("s") ? raw.substring(0, raw.length() - 1) : raw);
        }
        return out;
    }

    private static List<Entry> load() {
        try (InputStream in = new ClassPathResource("help/guide.json").getInputStream()) {
            JsonNode root = JsonMapper.builder().build().readTree(in);
            List<Entry> out = new ArrayList<>();
            for (JsonNode node : root) {
                List<String> keywords = new ArrayList<>();
                node.path("keywords").forEach(k -> keywords.add(k.asString()));
                out.add(new Entry(node.path("id").asString(), node.path("title").asString(),
                        node.path("area").asString(), node.path("text").asString(), List.copyOf(keywords)));
            }
            return List.copyOf(out);
        } catch (IOException e) {
            throw new UncheckedIOException("The help guide could not be read", e);
        }
    }
}
