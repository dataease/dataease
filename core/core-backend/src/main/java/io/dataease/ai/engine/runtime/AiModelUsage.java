package io.dataease.ai.engine.runtime;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.JsonNodeFactory;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiConversationDtos.Metering;
import io.dataease.api.ai.conversation.AiConversationDtos.ModelExchange;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** Provider-reported usage for the bounded upstream requests of one execution attempt. */
public final class AiModelUsage {
    private final List<Request> sent = new ArrayList<>();
    private final int maxModelRequests;
    private boolean finished;
    private String stage;

    // Set by the task scheduler before dispatch, never derived from a provider's response.
    public synchronized void stage(String stage) { this.stage = stage; }

    AiModelUsage(int maxModelRequests) {
        if (maxModelRequests < 1) throw AiErrors.error("configuration_unavailable");
        this.maxModelRequests = maxModelRequests;
    }

    public int maxModelRequests() { return maxModelRequests; }
    public synchronized int modelRequests() { return sent.size(); }
    public synchronized void requireRemaining() {
        if (sent.size() >= maxModelRequests) throw AiErrors.error("step_limit");
    }

    /** The counts reported for one upstream exchange can arrive in separate frames. */
    public static final class ProviderReport {
        private BigInteger input;
        private BigInteger output;
        private BigInteger total;

        public void capture(JsonNode report) {
            if (report != null && report.isObject()) merge(report, ProviderReport::firstReported);
        }

        private void merge(JsonNode report, BiFunction<JsonNode, BigInteger, BigInteger> mergeBreakdown) {
            input = mergeBreakdown.apply(report.get("prompt_tokens"), input);
            output = mergeBreakdown.apply(report.get("completion_tokens"), output);
            total = firstReported(report.get("total_tokens"), total);
        }

        private static BigInteger firstReported(JsonNode field, BigInteger previous) {
            return previous == null && field != null && field.isIntegralNumber() && field.bigIntegerValue().signum() >= 0
                    ? field.bigIntegerValue() : previous;
        }

        public ObjectNode json() {
            var result = JsonNodeFactory.instance.objectNode();
            if (input != null) result.put("prompt_tokens", input);
            if (output != null) result.put("completion_tokens", output);
            if (total != null) result.put("total_tokens", total);
            return result;
        }
    }

    final class Request {
        private final ProviderReport report = new ProviderReport();

        private final Runnable onSend;
        private String step;
        private long sentAt;
        private volatile Long firstResponse, firstContent, duration;
        private Integer reasoning;

        void progress(boolean content) {
            if (step == null || firstContent != null || !content && firstResponse != null) return;
            long elapsed = elapsed();
            if (firstResponse == null) firstResponse = elapsed;
            if (content) firstContent = elapsed;
        }

        void end() {
            if (step != null) duration = elapsed();
        }

        private long elapsed() { return (System.nanoTime() - sentAt) / 1_000_000; }

        private ModelExchange exchange() {
            return new ModelExchange(step, duration == null ? elapsed() : duration, firstResponse, firstContent,
                    report.input == null ? null : report.input.intValue(), report.output == null ? null : report.output.intValue(),
                    report.output != null && reasoning != null && reasoning > report.output.intValue() ? null : reasoning);
        }

        Request(Runnable onSend) { this.onSend = onSend; }

        ObjectNode reportedUsage() {
            synchronized (AiModelUsage.this) { return report.json(); }
        }

        void sent() {
            synchronized (AiModelUsage.this) {
                if (finished) throw AiErrors.error("cancelled");
                requireRemaining();
                onSend.run();
                step = stage;
                sentAt = System.nanoTime();
                sent.add(this);
            }
        }

        void report(JsonNode usage, int allocation) {
            if (usage == null || usage.isNull()) return;
            if (!usage.isObject()) throw AiErrors.error("response_invalid");
            synchronized (AiModelUsage.this) {
                report.merge(usage, this::reported);
                if (step != null && reasoning == null) {
                    var count = usage.path("completion_tokens_details").path("reasoning_tokens");
                    if (count.isMissingNode()) count = usage.path("reasoning_tokens");
                    if (count.isIntegralNumber() && count.canConvertToInt() && count.intValue() >= 0)
                        reasoning = count.intValue();
                }
                if (allocation > 0 && report.output != null && report.output.intValue() > allocation)
                    throw AiErrors.error("output_limit");
            }
        }

        private BigInteger reported(JsonNode field, BigInteger previous) {
            if (field == null || field.isNull()) return previous;
            if (!field.isIntegralNumber() || !field.canConvertToInt() || field.intValue() < 0
                    || previous != null && previous.intValue() != field.intValue()) throw AiErrors.error("response_invalid");
            return field.bigIntegerValue();
        }
    }

    public synchronized Metering finish(long elapsedMillis) {
        finished = true;
        long input = 0, output = 0;
        int inputReports = 0, outputReports = 0;
        for (Request request : sent) {
            if (request.report.input != null) {
                input += request.report.input.longValue();
                inputReports++;
            }
            if (request.report.output != null) {
                output += request.report.output.longValue();
                outputReports++;
            }
        }
        String status = inputReports == 0 && outputReports == 0 ? "MISSING"
                : inputReports == sent.size() && outputReports == sent.size() ? "COMPLETE" : "PARTIAL";
        return new Metering(elapsedMillis, inputReports == 0 ? null : input, outputReports == 0 ? null : output, status,
                stage == null ? null : sent.stream().map(Request::exchange).toList());
    }
}
