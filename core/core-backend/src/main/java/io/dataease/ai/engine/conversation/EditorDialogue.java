package io.dataease.ai.engine.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.runtime.AiToolProtocol.Message;

import java.util.*;

/** Only author-visible dialogue enters the prompt. Original tool results remain behind the history tool. */
record EditorDialogue(List<Message> recent, List<Map<String, Object>> notes) {
    record Exchange(String author, String text, Map<String, Object> facts) {
        int length() { return author.length() + text.length(); }
    }

    private static final int HISTORY_CHARACTERS = 6000;
    private static final int NOTE_CHARACTERS = 384;

    static EditorDialogue project(List<Exchange> history, ObjectMapper json) {
        boolean compact = history.size() > 6 || history.stream().mapToInt(Exchange::length).sum() > HISTORY_CHARACTERS;
        int remaining = HISTORY_CHARACTERS;
        var notes = new ArrayList<Map<String, Object>>();
        var recent = new ArrayList<Message>();
        for (var turn : history.reversed()) {
            var answer = new LinkedHashMap<>(turn.facts());
            if (compact && (!notes.isEmpty() || recent.size() >= 6 || turn.length() > remaining)) {
                // Spend the remaining space on the newest wording before abbreviating older turns.
                String author = excerpt(turn.author(), Math.max(NOTE_CHARACTERS, remaining));
                String text = excerpt(turn.text(), Math.max(NOTE_CHARACTERS, remaining - author.length()));
                answer.put("author", author);
                answer.put("text", text);
                notes.addFirst(answer);
            } else {
                answer.put("text", turn.text());
                recent.addFirst(Message.text("assistant", json.valueToTree(answer).toString()));
                recent.addFirst(Message.text("user", turn.author()));
            }
            remaining -= turn.length();
        }
        return new EditorDialogue(recent, notes);
    }

    // Keep both ends of a long paste, including any question or clarification that follows it.
    static String excerpt(String text) {
        return excerpt(text, NOTE_CHARACTERS);
    }

    private static String excerpt(String text, int limit) {
        if (text.length() <= limit) return text;
        int head = limit / 2, tail = text.length() - head;
        if (Character.isLowSurrogate(text.charAt(head))) head--;
        if (Character.isLowSurrogate(text.charAt(tail))) tail++;
        return text.substring(0, head) + " […] " + text.substring(tail);
    }
}
