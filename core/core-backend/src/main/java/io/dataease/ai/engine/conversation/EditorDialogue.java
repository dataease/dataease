package io.dataease.ai.engine.conversation;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.engine.runtime.AiToolProtocol.Message;

import java.util.*;

/** Only author-visible dialogue enters the prompt. Original tool results remain behind the history tool. */
record EditorDialogue(List<Message> recent, List<Map<String, Object>> notes) {
    record Exchange(String author, String text, Map<String, Object> facts) {
        int length() { return author.length() + text.length(); }
    }

    private static final int HISTORY_CHARACTERS = 6000, RECENT_CHARACTERS = 3200;
    private static final int NOTE_CHARACTERS = 384;

    static EditorDialogue project(List<Exchange> history, ObjectMapper json) {
        int first = 0;
        if (history.size() > 6 || history.stream().mapToInt(Exchange::length).sum() > HISTORY_CHARACTERS) {
            first = history.size();
            int remaining = RECENT_CHARACTERS;
            while (first > 0 && history.size() - first < 3) {
                remaining -= history.get(first - 1).length();
                if (remaining < 0) break;
                first--;
            }
        }
        var notes = new ArrayList<Map<String, Object>>();
        var recent = new ArrayList<Message>();
        for (int i = 0; i < history.size(); i++) {
            var turn = history.get(i);
            var answer = new LinkedHashMap<>(turn.facts());
            if (i < first) {
                answer.put("author", excerpt(turn.author()));
                answer.put("text", excerpt(turn.text()));
                notes.add(answer);
            } else {
                answer.put("text", turn.text());
                recent.add(Message.text("user", turn.author()));
                recent.add(Message.text("assistant", json.valueToTree(answer).toString()));
            }
        }
        return new EditorDialogue(recent, notes);
    }

    // Keep both ends of a long paste, including any question or clarification that follows it.
    static String excerpt(String text) {
        if (text.length() <= NOTE_CHARACTERS) return text;
        int head = NOTE_CHARACTERS / 2, tail = text.length() - head;
        if (Character.isLowSurrogate(text.charAt(head))) head--;
        if (Character.isLowSurrogate(text.charAt(tail))) tail++;
        return text.substring(0, head) + " […] " + text.substring(tail);
    }
}
