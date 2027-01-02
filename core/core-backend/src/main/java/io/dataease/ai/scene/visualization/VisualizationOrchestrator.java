package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.Context;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiConversationDtos.Result;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Open;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Set;

/**
 * One per authoring task, retained over transport and correction attempts. Called under the
 * conversation lock. Scheduling, identity, cancellation and native reads belong to the runtime.
 */
public final class VisualizationOrchestrator {
    private static final Set<String> RESPONSE_LIMITS = Set.of("response_limit", "output_limit", "response_truncated");
    private static final Set<String> OPTIONAL_FAILURES = Set.of(
            "response_invalid", "response_empty", "response_incomplete",
            "timeout", "execution_timeout", "model_idle_timeout", "provider_request_timeout", "provider_gateway_timeout",
            "connection_failed", "provider_rate_limit", "provider_unavailable", "upstream_failed");
    private static final Set<String> LAYOUT_LIMITS = Set.of("step_limit", "concurrency", "input_limit", "unsupported");

    private AiVisualizationScene.Analysis analysis;
    private boolean requestedSupplement;
    private boolean recovered;
    private int proposals;
    private boolean requestedDataReview;
    private boolean requestedSectionReview;

    public static String stage(Open open, boolean correcting) {
        if (correcting) return "repair";
        if (open.checkLayout() != null && open.checkLayout().render() != null) return "visualReview";
        if (open.route() != null && open.route().specialist() != null) return open.route().specialist();
        return open.action();
    }

    // JSON mode on some providers requires the literal format in a message.
    // Keep this in the trusted instruction, independent of user or field text.
    public static String jsonInstruction(String instruction) {
        return instruction.contains("JSON") ? instruction : instruction + "\n只返回一个 JSON 对象。";
    }

    public record Budget(long deadline, int remainingRequests, int inputLimit) {
        public boolean canExplore(AiVisualizationScene.Exploration probe) {
            return probe != null && fits(probe.requestBudget(), probe.instruction(), probe.input());
        }

        public boolean canReviewIntent(AiVisualizationScene.DataReview probe) {
            // Reserve one call for a correction if the narrow route missed an operation.
            return fits(2, probe.instruction(), probe.input());
        }

        private boolean fits(int requests, String instruction, String input) {
            return remainingRequests >= requests
                    && deadline - System.currentTimeMillis() >= 8000
                    && fitsPrompt(instruction, input);
        }

        public boolean fitsPrompt(String instruction, String input) {
            return inputLimit <= 0 || jsonInstruction(instruction).length() + input.length() <= inputLimit;
        }

        // Do not cut off a useful plan at a fixed 12 s on slower deployments. Reserve time for
        // chart generation, validation and the native layout even if the planner stalls.
        public long explorationDeadline() {
            long now = System.currentTimeMillis();
            return Math.min(deadline - 5000, now + Math.clamp((deadline - now) / 3, 3000, 45000));
        }

        public long specialistDeadline() { return deadline - 2000; }
    }

    public static boolean optionalAnalysisFailure(Throwable failure) {
        if (!(failure instanceof AiErrors.Failure)) return false;
        String code = AiErrors.taskCode(failure);
        // An unsupported optional parameter may be skipped. Authentication,
        // authorization and unclassified rejections must still stop the task.
        return optionalFailure(code) || "provider_unsupported".equals(AiErrors.conversationCode(code, failure));
    }

    private static boolean optionalFailure(String code) {
        return OPTIONAL_FAILURES.contains(code) || RESPONSE_LIMITS.contains(code);
    }

    static boolean responseLimited(String code) {
        return code != null && RESPONSE_LIMITS.contains(code);
    }

    public static boolean canUseNativeLayout(String code) {
        return code != null && (optionalFailure(code) || LAYOUT_LIMITS.contains(code));
    }

    public void observed(AiVisualizationScene.Analysis value) { analysis = value; }

    public void supplemented(AiVisualizationScene.Analysis supplement) {
        if (supplement != null) analysis = analysis == null ? supplement : analysis.withEvidence(supplement);
    }

    public void confirmReportScope(String content, String question) {
        if (analysis != null) analysis = analysis.withReportScope(content, question);
    }

    public String completeBindings(String reply) {
        return analysis == null ? reply : analysis.completeReport(reply);
    }

    public String completeBindings(String reply, Context context, boolean retry) {
        var bound = completeBindings(reply);
        return retry && analysis != null ? analysis.recoverContent(bound, context) : bound;
    }

    public ScreenSectionReview sectionReview(String content, String question) {
        if (analysis == null || requestedSectionReview || requestedDataReview || proposals != 0) return null;
        var review = analysis.sectionReview(content, question);
        if (review != null) requestedSectionReview = true;
        return review;
    }

    public Prompt content(Prompt prompt, int limit) {
        requestedSupplement = false;
        if (analysis == null) return prompt;
        var messages = new ArrayList<>(prompt.getInstructions());
        if (messages.getFirst() instanceof SystemMessage system) {
            String selected = jsonInstruction(analysis.contentInstruction(system.getText()));
            if (!selected.equals(system.getText())) messages.set(0, new SystemMessage(selected));
        }
        var recovery = analysis.recoveryInstruction();
        if (recovery != null) {
            if (recovered || !(messages.getFirst() instanceof SystemMessage system)) return prompt;
            messages.set(0, new SystemMessage(system.getText() + "\n\n" + recovery));
        }
        messages.set(messages.size() - 1, new UserMessage(analysis.enrich(messages.getLast().getText())));
        if (limit > 0 && messages.stream().mapToInt(m -> m.getText().length()).sum() > limit) return prompt;
        requestedSupplement = recovery != null;
        return new Prompt(messages, prompt.getOptions());
    }

    // Only the first buffered page plan can be retried here. Never replay a partial
    // reply, perform another exploration or substitute a different set of datasets.
    public Prompt compactContent(Prompt accepted, Throwable failure, Budget budget) {
        if (analysis == null || !(failure instanceof AiErrors.Failure known)
                || !RESPONSE_LIMITS.contains(known.safeCode())
                || budget.remainingRequests() < 1 || budget.deadline() <= System.currentTimeMillis()) return null;
        var messages = new ArrayList<>(accepted.getInstructions());
        if (!(messages.getFirst() instanceof SystemMessage system)) return null;
        String compact = analysis.compactContentInstruction(system.getText());
        if (compact == null || compact.length() >= system.getText().length()) return null;
        messages.set(0, new SystemMessage(jsonInstruction(compact)));
        return new Prompt(messages, accepted.getOptions());
    }

    public boolean takeSupplement() {
        if (!requestedSupplement || recovered) return false;
        requestedSupplement = false;
        recovered = true;
        return true;
    }

    public sealed interface Step permits Review, Layout, Ready { }
    public record Review(AiVisualizationScene.DataReview audit, boolean intent) implements Step { }
    public record Layout(AiVisualizationScene.CreationLayout design) implements Step { }
    public record Ready(Result result) implements Step { }

    // The caller has already decoded and authorized the entire proposal, including a patch.
    // A transport retry is not a new proposal. A repaired proposal must still answer the question.
    public Result refine(AiVisualizationScene scene, Context context, Result result, String content, boolean correction) {
        // A malformed page or rejected binding consumes a correction before
        // validate() counts a proposal. Compact equivalent automatic views on
        // that retry too. All data, source and author checks still run below.
        return scene.compactRevision(context, result, content, proposals == 0 && !correction, analysis);
    }

    public AiVisualizationScene.BindingCheck validate(AiVisualizationScene scene, Context context, Result result,
                                                       String content, boolean reviewPresentation) {
        scene.checkProposal(context, result, content, ++proposals, analysis, reviewPresentation);
        if (analysis != null) analysis.beforeDataReview(context, result.visualization(), proposals == 1);
        return scene.checkBindings(context, result.visualization(), content, analysis);
    }

    public Step next(AiVisualizationScene scene, Context context, String question, String content,
                     Result result, boolean reviewed) {
        if (result.visualization() != null && result.visualization().guidance() != null) return new Ready(result);
        if (!reviewed) {
            // A rejected first proposal may have been rewritten as a
            // native chart to keep the source filters. It has not yet had
            // its axes checked. A reviewed reply never re-enters this block.
            if (proposals == 1 || result.visualization() != null && result.visualization().changes() != null) {
                var intent = VisualizationIntentReview.prepare(question, result, AiVisualizationScene.routingEmptyCanvas(context));
                if (intent == null) intent = AiVisualizationScene.checkChartIntent(context, question, result);
                if (intent != null) return new Review(intent, true);
            }
            // A structurally invalid draft never reached the data reviewer.
            // The checked query can return stronger evidence than planning saw.
            // Reuse it before the reviewer sees the final list of chart keys.
            var prepared = analysis == null ? result : scene.compactRevision(context, result, content, true, analysis);
            var audit = scene.dataReview(context, question, prepared, analysis, !requestedDataReview, content);
            if (audit != null) {
                requestedDataReview = true;
                return new Review(audit, false);
            }
            result = prepared;
        }
        var design = scene.creationLayout(context, question, content, result, analysis);
        return design == null ? new Ready(result) : new Layout(design);
    }

    public Result deliver(Result result, String question, Locale locale) {
        if (analysis == null || result.visualization() == null) return result;
        analysis.review(result.visualization(), question);
        return analysis.deliver(result, question, locale);
    }
}
