package io.dataease.ai.engine.conversation;

import java.util.*;

/** Only author-visible dialogue enters the prompt. Original tool results remain behind the history tool. */
final class EditorDialogue {
    record Exchange(String author, String text, Map<String, Object> facts) {}

    private static final int HISTORY_CHARACTERS = 6000;
    private static final int NOTE_CHARACTERS = 384;

    static List<Map<String, Object>> project(List<EditorStepHistory.Answer> history) {
        int remaining = HISTORY_CHARACTERS;
        var dialogue = new ArrayList<Map<String, Object>>();
        for (var entry : history.reversed()) {
            var turn = entry.dialogue();
            if (turn == null) continue;
            var answer = new LinkedHashMap<>(turn.facts());
            answer.put("author", excerpt(turn.author(), Math.max(NOTE_CHARACTERS, remaining)));
            remaining -= turn.author().length();
            answer.put("text", excerpt(turn.text(), Math.max(NOTE_CHARACTERS, remaining)));
            remaining -= turn.text().length();
            dialogue.addFirst(answer);
        }
        return dialogue;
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
