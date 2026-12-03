package io.dataease.ai.support;

import java.util.Collections;
import java.util.IdentityHashMap;

/** Client diagnostics contain exception types and frames, never raw exception messages. */
public final class AiFailureTrace {
    private AiFailureTrace() { }

    public static String format(Throwable failure) {
        var output = new StringBuilder();
        var seen = Collections.newSetFromMap(new IdentityHashMap<Throwable, Boolean>());
        for (int depth = 0; failure != null && depth < 8 && seen.add(failure); depth++, failure = failure.getCause()) {
            if (depth > 0) output.append("Caused by: ");
            output.append(failure.getClass().getName()).append('\n');
            var frames = failure.getStackTrace();
            for (int i = 0; i < Math.min(frames.length, 80); i++) {
                output.append("\tat ").append(frames[i]).append('\n');
            }
            if (frames.length > 80) output.append("\t... truncated\n");
        }
        return output.toString();
    }
}
