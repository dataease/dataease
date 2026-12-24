package io.dataease.ai.engine.conversation;

import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiToolConversationFeature;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;

import io.dataease.api.ai.conversation.AiConversationDtos.*;
import io.dataease.api.ai.conversation.AiVisualizationDtos;
import io.dataease.ai.scene.visualization.AiVisualizationReadScene;
import io.dataease.ai.scene.visualization.AiVisualizationScene;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import io.dataease.api.ai.runtime.*;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.CommunityUtils;
import jakarta.annotation.PreDestroy;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.context.request.RequestContextHolder;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** 有界临时会话；同步请求与受控异步执行共享身份、上下文及最终 Prompt 预算。 */
@Component
public class AiConversationManage implements AiToolConversationFeature {
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();
    private static final long SESSION_MILLIS = TimeUnit.MINUTES.toMillis(30);
    private static final long EDITOR_OFFLINE_MILLIS = TimeUnit.MINUTES.toMillis(5);
    private static final int MAX_SESSIONS = 200, MAX_USER_SESSIONS = 4, MAX_TURNS = 50, MAX_SINGLE_RESULTS = 10;
    private record OperationKey(AiAccess.Identity owner, String kind, String key) { }
    private static final class OperationBinding {
        final String fingerprint;
        volatile long expiresAt;
        volatile boolean ended;
        volatile State state;
        volatile Task task;
        // Cancellation may reach the registry before the original open has resolved its context.
        OperationBinding() {
            fingerprint = null;
            expiresAt = System.currentTimeMillis() + SESSION_MILLIS;
        }
        OperationBinding(String fingerprint, State state, Task task) {
            this.fingerprint = fingerprint; this.state = state; this.task = task;
            expiresAt = state.editor == null ? state.view.expiresAt() : Long.MAX_VALUE;
        }
    }
    private record HistoryTarget(AiConversationScene.Context context, int endExclusive) { }
    // Each turn freezes its own context. The connection belongs to their shared editor activity.
    private final class EditorActivity {
        volatile EditorBinding binding;
        long lastConnection;
        // A lost opening response must not reserve a slot indefinitely before the first bind.
        long offlineSince = editorMillis.getAsLong();

        synchronized boolean expired() {
            return binding == null && editorMillis.getAsLong() - offlineSince >= EDITOR_OFFLINE_MILLIS;
        }

        synchronized void disconnect(EditorBinding previous) {
            if (binding != previous) return;
            offlineSince = editorMillis.getAsLong();
            binding = null;
        }
    }
    public static final class EditorBinding implements AutoCloseable {
        // Order challenges at subscription time. HTTP binds may arrive after a replacement has disconnected.
        private static final AtomicLong NEXT = new AtomicLong();
        private final long order = NEXT.incrementAndGet();
        private final String subscription;
        private final BooleanSupplier connected;
        private volatile State state;

        public EditorBinding(String subscription, BooleanSupplier connected) {
            this.subscription = subscription;
            this.connected = connected;
        }
        public boolean current() { return state == null || state.editor.binding == this && !state.closed; }
        @Override public void close() {
            if (state == null) return;
            state.editor.disconnect(this);
        }
    }
    private static void requireConnection(State state, String subscription) {
        if (state.editor == null) return;
        var binding = state.editor.binding;
        if (binding == null || !binding.subscription.equals(subscription) || !binding.connected.getAsBoolean() || !binding.current())
            throw AiErrors.error("editor_disconnected");
    }
    private static final class State {
        EditorActivity editor;
        Object activity() { return editor == null ? this : editor; }
        boolean expired() {
            return editor == null ? System.currentTimeMillis() >= view.expiresAt() : editor.expired();
        }
        final Session view;
        final AiAccess.Identity owner;
        final AiConversationScene.Context context;
        final AiConversationScene.Context suggestionOrigin;
        final List<Message> history = new ArrayList<>();
        final List<AiToolProtocol.Message> toolHistory = new ArrayList<>();
        EditorStepHistory stepHistory = new EditorStepHistory();
        volatile List<HistoryTarget> historyTargets = List.of();
        final Set<String> deliveredTasks = new HashSet<>();
        Map<String, Object> selectedSuggestion = Map.of();
        int turns;
        long historyVersion;
        volatile boolean retired;
        String retryContinuation;
        Invoke invocation;
        final Map<String, Task> tasks = new LinkedHashMap<>();
        final Set<OperationKey> operations = new HashSet<>();
        Open opening;
        final boolean single;
        final AiAccess.AcceptedUsage usage;
        volatile boolean singleFinished;
        volatile boolean closed;
        boolean endedOffline;
        final Map<String, Run> runs = new LinkedHashMap<>();
        Run active;
        final AtomicBoolean executing = new AtomicBoolean();
        State(Session view, AiAccess.Identity owner, AiConversationScene.Context context, AiConversationScene.Context suggestionOrigin,
              boolean single, AiAccess.AcceptedUsage usage) {
            this.view = view; this.owner = owner; this.context = context; this.suggestionOrigin = suggestionOrigin;
            this.single = single; this.usage = usage;
        }
    }
    private static final class Task {
        final String id = UUID.randomUUID().toString();
        final State state;
        final Turn request;
        final Prompt prompt;
        final AiToolProtocol.Input input;
        final boolean toolConversation;
        final boolean synchronousHistory;
        final int priorAnswers;
        final EditorDialogue editorDialogue;
        final Map<String, Object> selectedSuggestion;
        final Locale editorLocale;
        long historyVersion;
        final Map<String, Run> retries = new HashMap<>();
        Run first, latest;
        Task(State state, Turn request, Prompt prompt, AiToolProtocol.Input input, long historyVersion, EditorDialogue editorDialogue, boolean synchronousHistory) {
            this.synchronousHistory = synchronousHistory;
            this.editorDialogue = editorDialogue;
            this.selectedSuggestion = selection(state, request);
            this.editorLocale = EditorDialogue.replyLocale(editorDialogue, request.text(), LocaleContextHolder.getLocale());
            this.state = state; this.request = request; this.prompt = prompt; this.input = input; this.historyVersion = historyVersion;
            priorAnswers = state.stepHistory.size();
            toolConversation = !input.tools().isEmpty() || !state.toolHistory.isEmpty();
        }
    }
    private static final int INLINE_TOOL_RESULT_BYTES = 2048;
    private static final long LEASE_MILLIS = 15000;
    private static final long EDITOR_GRACE_MILLIS = 30000;
    private record ConfirmedSuggestion(String id, int modelRequest) {}
    private static final class Run {
        final State state;
        final Task task;
        final String attemptId = UUID.randomUUID().toString();
        final String sourceAttemptId;
        final int attemptNumber;
        final long startedNanos;
        Metering metering;
        boolean replayUnsafe;
        String question;
        final AiRuntimeManage.StreamHandle stream;
        final boolean controlledOutput;
        int modelTextLength;
        boolean modelTextPresent;
        List<AiToolProtocol.Message> transcript = new ArrayList<>();
        final Set<String> toolIds = new HashSet<>(), toolRequests = new HashSet<>();
        AiConversationScene.ToolExecution tools;
        // Only successful calls contribute to the formal recommendation; raw bindings stay server-side.
        final List<Tool> resultTools = new ArrayList<>();
        final Map<Result, ConfirmedSuggestion> suggestions = new LinkedHashMap<>();
        final Map<Long, Tool> deferredTools = new HashMap<>();
        final Map<String, AiConversationScene.HistoricalStep> steps = new LinkedHashMap<>();
        int toolSteps;
        final Set<String> invalidRequests = new HashSet<>();
        final Map<String, Tool> retainedFailures = new HashMap<>();
        List<Event> events = new ArrayList<>();
        StringBuilder text = new StringBuilder();
        Result result;
        boolean visualizationApplicationChecked;
        String lastTool, proposedContent, failureCode, correction;
        long sequence, cursorBeforeTermination;
        final long leaseMillis;
        volatile long lease;
        volatile String status = "RUNNING";
        Run(State state, Task task, AiRuntimeManage.StreamHandle stream, long startedNanos, boolean editor, boolean controlledOutput) {
            this.startedNanos = startedNanos;
            this.controlledOutput = controlledOutput;
            leaseMillis = editor ? EDITOR_GRACE_MILLIS : LEASE_MILLIS;
            lease = task.synchronousHistory ? stream.deadline() : System.currentTimeMillis() + leaseMillis;
            this.state = state; this.task = task; this.question = task.request.text(); this.stream = stream;
            sourceAttemptId = task.latest == null ? null : task.latest.attemptId;
            attemptNumber = task.latest == null ? 1 : task.latest.attemptNumber + 1;
        }
    }
    private final EditorConversationRoute editorRoute;
    private final Map<String, State> sessions = new ConcurrentHashMap<>();
    // Keep only opaque IDs and whether they expired offline. Losing a marker must not
    // turn an unknown outcome into either a confirmed expiry or an authorization denial.
    private final Map<String, Boolean> offlineExpiry = Collections.synchronizedMap(new LinkedHashMap<>() {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Boolean> eldest) {
            return size() > MAX_SESSIONS * (MAX_TURNS + 1);
        }
    });
    // Standalone requests can create state, so their keys survive close until the replay deadline.
    private final Map<OperationKey, OperationBinding> operations = new ConcurrentHashMap<>();
    // An editor follow-up requires its original session ID. The retired/closed source prevents
    // replay after cleanup. Live keys are bounded by the activity's snapshots and shared turn limit.
    private final Map<OperationKey, OperationBinding> editorOperations = new ConcurrentHashMap<>();

    private OperationBinding lookup(OperationKey key) {
        var binding = operations.get(key);
        return binding == null ? editorOperations.get(key) : binding;
    }

    private String fingerprint(Object... values) {
        var input = new StringBuilder();
        for (Object value : values) { String text = value == null ? null : value.toString(); input.append(text == null ? -1 : text.length()).append(':'); if (text != null) input.append(text); }
        return AiPromptFingerprint.of(new Prompt(input.toString()));
    }
    private String invocation(Invoke request) { return fingerprint("invoke", request.scene(), request.resourceId(), request.editorId(), request.sql(), request.text()); }
    private OperationBinding operation(AiAccess.Identity owner, String kind, String key, String fingerprint) {
        if (key == null) return null;
        var binding = lookup(new OperationKey(owner, kind, key));
        if (binding != null) {
            if (binding.fingerprint != null && !binding.fingerprint.equals(fingerprint)) throw AiErrors.error("conflict");
            if (binding.state == null || System.currentTimeMillis() >= binding.expiresAt) {
                if (binding.ended) throw ended(owner);
                throw AiErrors.error("scope_changed");
            }
        }
        return binding;
    }
    private OperationBinding bind(State state, String kind, String key, String fingerprint, Task task) {
        if (key == null) return null;
        synchronized (operations) {
            var existing = operation(state.owner, kind, key, fingerprint);
            if (existing != null) return existing;
            boolean followUp = state.editor != null && (task != null || state.opening.previousSessionId() != null);
            if (!followUp && operations.size() >= MAX_SESSIONS * (MAX_TURNS + 1))
                throw AiErrors.error(state.editor == null ? "concurrency" : "session_capacity");
            var operationKey = new OperationKey(state.owner, kind, key);
            var binding = new OperationBinding(fingerprint, state, task);
            (followUp ? editorOperations : operations).put(operationKey, binding);
            state.operations.add(operationKey);
            return binding;
        }
    }
    private final Map<String, AiConversationScene> scenes;
    private final ObjectProvider<AiRuntimeManage> runtime;
    private final AiAccess access;
    private final ScheduledExecutorService expiry = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "de-ai-sessions"); thread.setDaemon(true); return thread;
    });
    private final LongSupplier editorMillis;
    public AiConversationManage(ObjectProvider<AiConversationScene> scenes, ObjectProvider<AiRuntimeManage> runtime, AiAccess access) {
        this(scenes, runtime, access, 1);
    }
    @Autowired
    public AiConversationManage(ObjectProvider<AiConversationScene> scenes, ObjectProvider<AiRuntimeManage> runtime,
                                AiAccess access, @Value("${dataease.machine-id:1}") long machineId) {
        this(scenes, runtime, access, machineId, () -> TimeUnit.NANOSECONDS.toMillis(System.nanoTime()));
    }
    public AiConversationManage(ObjectProvider<AiConversationScene> scenes, ObjectProvider<AiRuntimeManage> runtime,
                                AiAccess access, long machineId, LongSupplier editorMillis) {
        this.editorRoute = new EditorConversationRoute(machineId);
        this.editorMillis = editorMillis;
        this.scenes = scenes.stream().collect(Collectors.toUnmodifiableMap(AiConversationScene::code, scene -> scene));
        this.runtime = runtime; this.access = access;
        expiry.scheduleWithFixedDelay(this::expire, 1, 1, TimeUnit.SECONDS);
    }
    @Override public boolean supportsStreaming() { return true; }
    @Override public String code() { return "development-assistant"; }
    public List<Resource> resources() {
        var owner = identity();
        return access.withAcceptedUsage(access.acceptUsage(owner), () -> authorized(owner, () -> scene("sql").resources().stream().map(resource -> new Resource(resource.id(), resource.name())).toList()));
    }
    public Session open(Open request) {
        return open(request, false);
    }
    private Session open(Open request, boolean single) {
        AiAccess.Identity owner = identity();
        if (request == null || request.editorId() == null || request.editorId().isBlank() || request.editorId().length() > 100
                || request.sql() != null && request.sql().length() > 30000) throw AiErrors.error("invalid");
        if (request.resourceId() != null && !request.resourceId().matches("[0-9]{1,20}|")) {
            if (!request.resourceId().matches(AiVisualizationDtos.UNSAVED_CANVAS)) throw AiErrors.error("invalid");
            if (!"visualization-design".equals(request.scene())) throw AiErrors.error("forbidden");
        }
        key(request.openKey());
        String opening = fingerprint("open", single, request.scene(), request.resourceId(), request.editorId(), request.sql());
        if (Boolean.TRUE.equals(request.isCross())) opening = fingerprint("cross", opening);
        if (request.systemVariableNames() != null)
            opening = fingerprint("variables", opening, io.dataease.utils.JsonUtil.toJSONString(request.systemVariableNames()));
        String draftVersion = AiPromptFingerprint.of(new Prompt(Objects.toString(request.sql(), "")));
        if (request.calcField() != null) {
            if (!"dataset-calc-field".equals(request.scene())) throw AiErrors.error("invalid");
            String draft = (String) io.dataease.utils.JsonUtil.toJSONString(request.calcField());
            if (draft == null) throw AiErrors.error("invalid");
            if (draft.length() > 512_000) throw AiErrors.error("input_limit");
            draftVersion = fingerprint(draftVersion, draft);
            opening = fingerprint(opening, draftVersion);
        }
        if (request.visualization() != null) {
            if (!"visualization-design".equals(request.scene())) throw AiErrors.error("invalid");
            String draft = (String) io.dataease.utils.JsonUtil.toJSONString(request.visualization());
            // Native editing keeps other available field groups server-side for scoped reads.
            int maxDraft = request.visualization().nativeEdit() == null ? 160_000 : 512_000;
            if (draft == null || draft.length() > maxDraft) throw AiErrors.error("input_limit");
            draftVersion = fingerprint(draftVersion, draft);
            opening = fingerprint(opening, draftVersion);
        }
        if (request.interpretation() != null) {
            if (!"visualization-read".equals(request.scene()) || request.previousSessionId() != null || single)
                throw AiErrors.error("invalid");
            String read = (String) io.dataease.utils.JsonUtil.toJSONString(request.interpretation());
            if (read == null || read.length() > 64_000) throw AiErrors.error("input_limit");
            draftVersion = fingerprint(draftVersion, read);
            opening = fingerprint(opening, draftVersion);
        }
        if (request.preview() != null) {
            opening = fingerprint("preview", opening, request.preview());
        }
        if (request.previousSessionId() != null) opening = fingerprint("continue", opening, request.previousSessionId());
        if (request.previousExecutionId() != null) {
            if (request.previousSessionId() == null) throw AiErrors.error("invalid");
            opening = fingerprint("continue-retry", opening, request.previousExecutionId());
        }
        if (request.suggestionReference() != null) opening = fingerprint("suggestion-reference", opening, request.suggestionReference());
        var priorOpening = operation(owner, "open", request.openKey(), opening);
        if (priorOpening != null) return replayOpening(owner, priorOpening);
        var scene = scene(request.scene());
        var usage = access.acceptUsage(owner);
        var context = access.withAcceptedUsage(usage, () -> authorized(owner, () -> {
            var resolved = scene.resolve(request);
            scene.authorize(resolved);
            if (scene instanceof AiVisualizationScene visualization && request.visualization().dialogue() != null) {
                if (single || request.previousSessionId() != null) throw AiErrors.error("invalid");
                return visualization.withDialogue(resolved, visualizationTurns(owner, request));
            }
            return resolved;
        }));
        State source = null;
        long sourceHistory = 0;
        if (request.previousSessionId() != null) {
            if (single || request.previousSessionId().isBlank() || request.previousSessionId().length() > 100) throw AiErrors.error("invalid");
            source = owned(request.previousSessionId());
            synchronized (source) {
                check(source);
                if (source.single || !source.view.scene().equals(scene.code())
                        || !scene.continues(source.context, context) || !source.view.editorId().equals(request.editorId())) throw AiErrors.error("scope_changed");
                sourceHistory = source.historyVersion;
            }
        }
        var suggestionOrigin = verifySuggestionReference(source, request.suggestionReference());
        String id = scene.editorConversation() && !single ? editorRoute.create(owner, request.editorId()) : UUID.randomUUID().toString();
        var view = new Session(id, UUID.randomUUID().toString(), scene.code(), context.resourceId(), context.resourceName(), request.editorId(),
                scene.editorConversation() && !single ? 0 : source == null ? System.currentTimeMillis() + SESSION_MILLIS : source.view.expiresAt(),
                context.revision(), draftVersion, "dataset-sql".equals(scene.code()) ? context.isCross() : null);
        State created = new State(view, owner, context, suggestionOrigin, single, usage);
        if (scene.editorConversation() && !single) created.editor = source == null ? new EditorActivity() : source.editor;
        // Resolution reads physical metadata. Only the final idempotency, history and capacity checks share the registry lock.
        OperationBinding duplicate;
        synchronized (sessions) {
            var existing = operation(owner, "open", request.openKey(), opening);
            if (existing == null) {
                for (var state : sessions.values()) if (state.expired()) invalidate(state);
                if (source != null) synchronized (source) {
                    requireLive(source);
                    if (source.retired && request.previousExecutionId() == null
                            || request.previousExecutionId() != null && !request.previousExecutionId().equals(source.retryContinuation))
                        throw AiErrors.error("scope_changed");
                    if (source.executing.get() || source.historyVersion != sourceHistory) throw AiErrors.error("concurrency");
                    if (scene.retainsDialogue(source.context, context)) {
                        created.stepHistory = source.stepHistory;
                        if (source.context.resourceId().equals(context.resourceId()) && source.context.isCross() == context.isCross())
                            created.selectedSuggestion = source.selectedSuggestion;
                        created.history.addAll(source.history); created.toolHistory.addAll(source.toolHistory);
                        var targets = new ArrayList<>(source.historyTargets);
                        int size = source.toolHistory.isEmpty() ? source.history.size() : source.toolHistory.size();
                        int lastEnd = source.historyTargets.isEmpty() ? 0 : source.historyTargets.getLast().endExclusive();
                        if (size > lastEnd) targets.add(new HistoryTarget(source.context, size));
                        created.historyTargets = List.copyOf(targets);
                    }
                    created.turns = source.turns; created.historyVersion = source.historyVersion;
                }
                // Reject before retiring a previous context. A full registry must not break a live editor.
                requireCapacity(created, true);
                boolean retainEveryTurn = scene.editorConversation();
                var retained = sessions.values().stream().filter(state -> same(state.owner, owner) && canEvict(state)
                        && retainEveryTurn == scene(state.view.scene()).editorConversation()).toList();
                if (retained.size() >= (retainEveryTurn ? MAX_TURNS : MAX_SINGLE_RESULTS))
                    evictOldest(retained);
                if (source == null || created.editor == null) {
                    long occupied = sessions.values().stream().map(State::activity).distinct().count();
                    if (occupied >= MAX_SESSIONS) {
                        var available = sessions.values().stream().filter(this::canEvict).toList();
                        if (available.isEmpty())
                            throw AiErrors.error(created.editor == null ? "concurrency" : "session_capacity");
                        evictOldest(available);
                    }
                }
                created.opening = request;
                bind(created, "open", request.openKey(), opening, null);
                // Replaced idle editors keep only bounded result/task records; no history or interaction quota.
                if (!single) for (State previous : sessions.values()) {
                    if (previous.single || !same(previous.owner, owner) || !previous.view.editorId().equals(request.editorId())) continue;
                    synchronized (previous) {
                        if (previous.executing.get()) continue;
                        if (previous.retired && previous.retryContinuation == null) {
                            // Keep the initial open for idempotency, the bound context for reconnect,
                            // and every execution for suggestions/retry. Empty abandoned opens can go.
                            if (previous.editor != null && previous.opening.previousSessionId() != null && previous.runs.isEmpty()) {
                                var binding = previous.editor.binding;
                                if (binding == null || binding.state != previous) invalidate(previous);
                            }
                            continue;
                        }
                        previous.retryContinuation = null;
                        previous.retired = true; previous.history.clear(); previous.toolHistory.clear();
                        // Frozen results/retries still depend on every historical resource's authority.
                        for (Run old : previous.runs.values()) discardText(old, scene.editorConversation());
                    }
                }
                sessions.put(id, created);
                return view;
            }
            duplicate = existing;
        }
        return replayOpening(owner, duplicate);
    }
    private Session replayOpening(AiAccess.Identity owner, OperationBinding opening) {
        State state = opening.state;
        if (state == null) throw opening.ended ? ended(owner) : AiErrors.error("scope_changed");
        check(state);
        return state.view;
    }
    private void requireCapacity(State candidate, boolean opening) {
        long occupied = sessions.values().stream()
                .filter(state -> same(state.owner, candidate.owner) && !state.expired())
                .filter(state -> candidate.editor == null || candidate.editor != state.editor)
                .filter(state -> state.executing.get() || !state.singleFinished && !state.retired
                        && !(opening && !candidate.single && !state.single && state.view.editorId().equals(candidate.view.editorId())))
                .map(State::activity)
                .distinct().count();
        if (occupied >= MAX_USER_SESSIONS)
            throw AiErrors.error(candidate.editor == null ? "concurrency" : "session_capacity");
    }
    private List<AiVisualizationScene.CompletedTurn> visualizationTurns(AiAccess.Identity owner, Open request) {
        var entries = request.visualization().dialogue();
        if (entries.size() > 6 || !Set.of("create", "add", "modify", "layout", "check", "route", "arrange").contains(request.visualization().action()))
            throw AiErrors.error("invalid");
        var answers = new ArrayList<AiVisualizationScene.CompletedTurn>();
        var seen = new HashSet<String>();
        for (var entry : entries) {
            if (entry == null || entry.state() == null || !Set.of("applied", "pending", "previous").contains(entry.state())
                    || entry.targetIds() != null && (entry.targetIds().size() > 128 || entry.targetIds().stream()
                    .anyMatch(id -> id == null || id.isBlank() || id.length() > 100))) throw AiErrors.error("invalid");
            var proof = entry.proof();
            if (proof == null || proof.sessionId() == null || proof.executionId() == null || !seen.add(proof.executionId())) continue;
            // Missing, expired or revoked references carry no history; they cannot block a new authorized request.
            State source = sessions.get(proof.sessionId());
            if (source == null || !same(owner, source.owner) || source.single
                    || !request.scene().equals(source.view.scene()) || !request.editorId().equals(source.view.editorId())
                    || !Objects.equals(request.resourceId(), source.view.resourceId())
                    || !Objects.equals(proof.contextVersion(), source.view.contextVersion())
                    || !Objects.equals(proof.draftVersion(), source.view.draftVersion())) continue;
            synchronized (source) {
                if (source.closed || source.expired()) continue;
                Run run = source.runs.get(proof.executionId());
                if (run == null || run.task.latest != run || !"COMPLETED".equals(run.status) || run.result == null
                        || run.result.visualization() == null || run.result.visualization().contextReads() != null) continue;
                try {
                    check(source);
                    run.stream.verifyDelivery();
                } catch (AiErrors.Failure failure) {
                    if (Set.of("forbidden", "scope_changed", "result_expired", "cancelled").contains(failure.safeCode())) continue;
                    throw failure;
                }
                var selection = request.visualization().filterChoice();
                if (selection != null && selection.componentId() != null && proof.equals(selection.proof())
                        && !run.visualizationApplicationChecked) throw AiErrors.error("scope_changed");
                answers.add(new AiVisualizationScene.CompletedTurn(source.context, run.task.request.text(), run.result.visualization(), entry));
            }
        }
        return answers;
    }

    private boolean canEvict(State state) {
        // Every frozen proposal stays available until its editing activity ends.
        return state.editor == null && (state.singleFinished || state.retired) && !state.executing.get();
    }
    private void evictOldest(List<State> candidates) {
        candidates.stream().min(Comparator.comparingLong(state -> state.view.expiresAt())).ifPresent(this::invalidate);
    }
    /** A button owns an isolated editing activity, without requiring or reusing chat history. */
    public Execution invoke(String capability, Invoke request) {
        if (request == null || !Objects.equals(capability, scene(request.scene()).capability())) throw AiErrors.error("unsupported");
        key(request.submissionKey());
        var owner = identity();
        synchronized (sessions) {
            var prior = operation(owner, "task", request.submissionKey(), invocation(request));
            if (prior != null) {
                Task task = prior.task; if (task == null) throw AiErrors.error("scope_changed");
                synchronized (task.state) {
                    check(task.state);
                    return recordedReplay(task.first, true);
                }
            }
            Session session = open(new Open(request.scene(), request.resourceId(), request.editorId(), request.sql()), true);
            try {
                State state = sessions.get(session.sessionId()); state.invocation = request;
                start(session.sessionId(), new Turn(session.contextVersion(), request.text(), request.submissionKey()));
                return execution(state.tasks.values().iterator().next().first, true);
            } catch (RuntimeException failure) { State state = sessions.get(session.sessionId()); if (state != null) invalidate(state); throw failure; }
        }
    }
    private void key(String key) { if (key != null && (key.isBlank() || key.length() > 100)) throw AiErrors.error("invalid"); }
    private boolean rejectedFormula(Run run) {
        return run.result != null && run.result.calcField() != null
                && Set.of("INVALID", "PREVIEW_FAILED").contains(run.result.calcField().validation());
    }
    private boolean retryEligible(Run run) {
        return !run.replayUnsafe && (Set.of("FAILED", "CANCELLED").contains(run.status) || rejectedFormula(run));
    }
    private String retryQuestion(Task task) {
        Run source = task.latest;
        if (source == null || !scene(task.state.view.scene()).editorConversation()) return null;
        var previous = JSON.createObjectNode();
        String kind = source.stream.recovery().progress().stepKind();
        previous.put("step", rejectedFormula(source) || "TOOL".equals(kind) ? Objects.toString(source.lastTool, "TOOL") : Objects.toString(kind, "EXECUTION"));
        previous.put("reason", rejectedFormula(source) ? source.result.calcField().reason() : source.failureCode);
        if (source.correction != null) previous.put("validation", source.correction);
        previous.put("proposal", rejectedFormula(source) ? source.result.calcField().expression() : source.proposedContent);
        var question = JSON.createObjectNode();
        String frozen = task.input.messages().getLast().content();
        if (frozen.equals(task.request.text())) {
            // Raw author text stays a string, even when it looks like our JSON envelope.
            question.put("userMessage", frozen);
            question.set("currentTarget", JSON.valueToTree(targetData(task.state.context)));
        } else {
            try { question = JSON.readValue(frozen, com.fasterxml.jackson.databind.node.ObjectNode.class); }
            catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("invalid"); }
        }
        question.set("previousAttemptDiagnostics", previous);
        return question.toString();
    }
    private RecoveryProgress recoveryProgress(Run run) {
        var progress = run.stream.recovery().progress();
        return new RecoveryProgress(progress.stepId(), progress.stepKind(), progress.technicalRetries(), progress.corrections(), progress.reason());
    }
    private Execution execution(Run run, boolean context) {
        var state = run.state;
        return new Execution(state.view.sessionId(), run.stream.executionId(), state.view.contextVersion(), run.status, run.stream.deadline(),
                context ? state.view : null, run.task.id, run.attemptId, run.attemptNumber, run.sourceAttemptId, retryEligible(run), recoveryProgress(run));
    }
    /** Only a still-open, same-owner editing activity may become a background result's origin. */
    public void validateTaskOrigin(io.dataease.api.ai.task.AiTaskDtos.Origin origin,
                                   io.dataease.api.ai.task.AiTaskDtos.Submit input, AiConversationScene.Context context) {
        if (origin == null || origin.sessionId() == null) throw AiErrors.error("scope_changed");
        State state = owned(origin.sessionId());
        synchronized (state) {
            authorized(state, () -> { check(state); return null; });
            var view = state.view;
            if (state.single || state.retired || !Objects.equals(view.contextVersion(), origin.contextVersion())
                    || !Objects.equals(view.scene(), input.scene()) || !Objects.equals(view.editorId(), input.editorId())
                    || !Objects.equals(view.resourceId(), context.resourceId()) || !Objects.equals(view.resourceVersion(), context.revision())
                    || !Objects.equals(view.draftVersion(), AiPromptFingerprint.of(new Prompt(Objects.toString(input.sql(), ""))))) throw AiErrors.error("scope_changed");
        }
    }
    /** Adds a real model turn, including validated candidate SQL, without restoring any closed session. */
    public void appendTaskResult(io.dataease.api.ai.task.AiTaskDtos.Origin origin,
                                 io.dataease.api.ai.task.AiTaskDtos.Submit input, AiConversationScene.Context context,
                                 String attemptId, Result result) {
        validateTaskOrigin(origin, input, context);
        State state = owned(origin.sessionId());
        synchronized (state) {
            authorized(state, () -> { check(state); return null; });
            if (state.deliveredTasks.contains(attemptId)) return;
            if (state.executing.get()) throw AiErrors.error("concurrency");
            if (state.turns >= MAX_TURNS || state.stepHistory.size() >= MAX_TURNS) throw AiErrors.error("input_limit");
            String answer = result.text() + (result.sql() == null ? "" : "\nSQL:\n" + result.sql());
            if (state.toolHistory.isEmpty()) {
                state.history.add(new UserMessage(input.text())); state.history.add(new AssistantMessage(answer));
            } else {
                state.toolHistory.add(AiToolProtocol.Message.text("user", input.text()));
                state.toolHistory.add(AiToolProtocol.Message.text("assistant", answer));
            }
            if (scene(state.view.scene()).editorConversation()) state.stepHistory.record(attemptId, state.context, List.of());
            state.turns++; state.historyVersion++; state.deliveredTasks.add(attemptId);
        }
    }
    public Answer turn(String id, Turn request) {
        State state = owned(id);
        if (state.single || scene(state.view.scene()).structuredAnswer()) throw AiErrors.error("unsupported");
        if (request == null || request.text() == null || request.text().isBlank() || request.text().length() > 30000
                || !Objects.equals(request.contextVersion(), state.view.contextVersion())) throw AiErrors.error("scope_changed");
        Run lookup = null;
        synchronized (sessions) {
            synchronized (state) {
                if (state.retired) throw AiErrors.error("scope_changed");
                requireConnection(state, request.subscription());
                if (state.toolHistory.isEmpty() && scene(state.view.scene()).editorConversation()
                        && state.stepHistory.answers().stream().anyMatch(answer -> !answer.steps().isEmpty())) {
                    // A stopped execution can have recorded steps before any tool conversation was committed.
                    var task = prepareTask(state, request, List.of(EditorStepSearch.TOOL), true);
                    launch(state, task, null);
                    lookup = task.first;
                } else if (!state.executing.compareAndSet(false, true)) throw AiErrors.error("concurrency");
            }
        }
        if (lookup != null) return awaitSynchronousAnswer(lookup);
        try {
            authorized(state, () -> { check(state); return null; });
            if (state.turns >= MAX_TURNS || state.stepHistory.size() >= MAX_TURNS) throw AiErrors.error("input_limit");
            if (!state.toolHistory.isEmpty()) throw AiErrors.error("unsupported");
            var dialogue = editorDialogue(state, request.text());
            var messages = promptHistory(state, dialogue);
            messages.add(new UserMessage(currentQuestion(state, request, dialogue)));
            Prompt prompt = new Prompt(messages);
            var scope = new AiDataScope(id, state.view.contextVersion(), AiPromptFingerprint.of(prompt), false, null);
            var engine = runtime.getObject();
            var execution = engine.currentConversation(code(), scope);
            var response = engine.current(execution).call(prompt);
            // 身份和资源权限可能在模型执行时变化；交付和写入历史前再次复核。
            authorized(state, () -> { check(state); return null; });
            if (System.currentTimeMillis() >= execution.deadline()) throw AiErrors.error("timeout");
            String text = response.getResult().getOutput().getText();
            if (text == null || text.isBlank()) throw AiErrors.error("response_invalid");
            if (state.retired) throw AiErrors.error("scope_changed");
            var scene = scene(state.view.scene());
            if (scene.controlledEditorOutput()) text = scene.editorAnswer(state.context, request.text(), false, List.of(),
                    EditorDialogue.replyLocale(dialogue, request.text(), LocaleContextHolder.getLocale()));
            state.history.add(new UserMessage(request.text())); state.history.add(new AssistantMessage(text)); state.turns++; state.historyVersion++;
            if (scene(state.view.scene()).editorConversation()) {
                state.selectedSuggestion = selection(state, request);
                state.stepHistory.record(execution.executionId(), state.context, List.of());
            }
            return new Answer(id, execution.executionId(), state.view.contextVersion(), "COMPLETED", text);
        } finally { state.executing.set(false); }
    }
    private Answer awaitSynchronousAnswer(Run run) {
        State state = run.state;
        synchronized (state) {
            try {
                while ("RUNNING".equals(run.status)) {
                    long remaining = run.stream.deadline() - System.currentTimeMillis();
                    if (remaining <= 0) terminate(run, "FAILED", "timeout");
                    else state.wait(remaining);
                }
                authorized(state, () -> { check(state); return null; });
                if (!"COMPLETED".equals(run.status)) throw AiErrors.error(run.failureCode);
                return new Answer(state.view.sessionId(), run.stream.executionId(), state.view.contextVersion(),
                        run.status, run.result.text());
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                terminate(run, "CANCELLED", "cancelled");
                throw AiErrors.error("cancelled");
            } finally {
                state.runs.remove(run.stream.executionId());
            }
        }
    }

    private Task prepareTask(State state, Turn request, List<AiToolProtocol.Definition> definitions, boolean synchronousHistory) {
        var dialogue = editorDialogue(state, request.text());
        var messages = promptHistory(state, dialogue);
        var business = scene(state.view.scene());
        String question = authorized(state, () -> business.question(state.context, currentQuestion(state, request, dialogue)));
        messages.add(new UserMessage(question));
        var options = new OpenAiChatOptions();
        if (business.structuredAnswer()) options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
        var prompt = business.structuredAnswer() ? new Prompt(List.copyOf(messages), options) : new Prompt(List.copyOf(messages));
        return new Task(state, request, prompt,
                toolInput(state, messages.getFirst().getText(), question, definitions, dialogue), state.historyVersion, dialogue, synchronousHistory);
    }
    public Execution start(String id, Turn request) {
        State state = owned(id);
        if (request == null || request.text() == null || request.text().isBlank() || request.text().length() > 30000
                || !Objects.equals(request.contextVersion(), state.view.contextVersion())) throw AiErrors.error("scope_changed");
        key(request.submissionKey());
        synchronized (sessions) {
        synchronized (state) {
            authorized(state, () -> { check(state); return null; });
            String accepted = state.invocation == null ? fingerprint("chat", id, request.contextVersion(), request.text())
                    : invocation(new Invoke(state.invocation.scene(), state.invocation.resourceId(), state.invocation.editorId(), state.invocation.sql(), request.text(), request.submissionKey()));
            if (request.generationBasis() != null) accepted = fingerprint(accepted, request.generationBasis());
            var prior = operation(state.owner, "task", request.submissionKey(), accepted);
            if (prior != null) {
                if (prior.state != state || prior.task == null) throw AiErrors.error("conflict");
                return recordedReplay(prior.task.first, false);
            }
            if (state.retired || state.single && !state.runs.isEmpty()) throw AiErrors.error("unsupported");
            requireConnection(state, request.subscription());
            if (state.turns >= MAX_TURNS || state.tasks.size() >= 50) throw AiErrors.error("input_limit");
            var task = prepareTask(state, request, availableTools(state), false);
            var binding = bind(state, "task", request.submissionKey(), accepted, task);
            if (binding != null && binding.task != task) throw AiErrors.error("conflict");
            state.tasks.put(task.id, task);
            try { return launch(state, task, null); }
            catch (RuntimeException failure) {
                if (task.first == null) {
                    state.tasks.remove(task.id);
                    if (binding != null) {
                        var operationKey = new OperationKey(state.owner, "task", request.submissionKey());
                        (state.editor == null ? operations : editorOperations).remove(operationKey, binding);
                        state.operations.remove(operationKey);
                    }
                }
                throw failure;
            }
        }
        }
    }
    public Execution retry(String id, String executionId, Retry request) {
        State state = owned(id);
        synchronized (sessions) {
        synchronized (state) {
            authorized(state, () -> { check(state); return null; });
            if (request == null || request.retryKey() == null || request.expectedAttemptId() == null) throw AiErrors.error("invalid");
            key(request.retryKey());
            Run source = run(state, executionId); Task task = source.task;
            Run replay = task.retries.get(request.retryKey());
            if (replay != null) {
                if (!Objects.equals(replay.sourceAttemptId, request.expectedAttemptId())) throw AiErrors.error("conflict");
                return recordedReplay(replay, state.single);
            }
            if (!Objects.equals(source.attemptId, request.expectedAttemptId()) || task.latest != source) throw AiErrors.error("conflict");
            if (!retryEligible(source)) throw AiErrors.error("unsupported");
            requireConnection(state, request.subscription());
            scene(state.view.scene()).authorizeRetry(state.context);
            return launch(state, task, request.retryKey());
        }
        }
    }
    private Execution recordedReplay(Run run, boolean isolated) {
        runtime.getObject().recordExecutionRequest(run.stream.executionId());
        return execution(run, isolated);
    }
    /** Caller holds sessions then state: releasing and reacquiring an activity slot cannot race Open. */
    private Execution launch(State state, Task task, String retryKey) {
        if (state.singleFinished || state.retired) requireCapacity(state, false);
        if (state.runs.size() >= 50 || state.stepHistory.size() >= MAX_TURNS) throw AiErrors.error("input_limit");
        if (!state.executing.compareAndSet(false, true)) throw AiErrors.error("concurrency");
        long startedNanos = System.nanoTime();
        try {
            authorized(state, () -> { check(state); return null; });
            String id = state.view.sessionId();
            String retry = retryQuestion(task);
            var input = task.input;
            AiRuntimeManage.StreamHandle stream;
            if (task.toolConversation) {
                if (retry != null) {
                    var messages = new ArrayList<>(input.messages());
                    messages.set(messages.size() - 1, AiToolProtocol.Message.text("user", retry));
                    input = new AiToolProtocol.Input(messages, input.tools());
                }
                var scope = new AiDataScope(id, state.view.contextVersion(), AiToolProtocol.fingerprint(input), false, null);
                stream = runtime.getObject().streamTools(code(), scope, input, scene(state.view.scene()).maxCallsPerReply());
            } else {
                var prompt = task.prompt;
                if (retry != null) {
                    var messages = new ArrayList<>(prompt.getInstructions());
                    messages.set(messages.size() - 1, new UserMessage(retry));
                    prompt = new Prompt(messages, prompt.getOptions());
                }
                var scope = new AiDataScope(id, state.view.contextVersion(), AiPromptFingerprint.of(prompt), false, null);
                stream = runtime.getObject().stream(code(), scope, prompt);
            }
            var scene = scene(state.view.scene());
            var run = new Run(state, task, stream, startedNanos, !state.single && scene.editorConversation(), scene.controlledEditorOutput());
            run.tools = scene.beginTurn(state.context, task.request.text());
            stream.recovery().link(new AiExecutionLink(task.id, run.attemptId, run.attemptNumber, run.sourceAttemptId));
            if (stream instanceof AiRuntimeManage.ToolStreaming) run.transcript.addAll(input.messages());
            for (Run old : state.runs.values()) discardText(old, scene(state.view.scene()).editorConversation());
            if (!state.single && scene(state.view.scene()).editorConversation())
                state.stepHistory.record(stream.executionId(), state.context, List.of());
            state.runs.put(stream.executionId(), run); state.active = run; state.singleFinished = false;
            task.latest = run; if (task.first == null) task.first = run;
            if (retryKey != null) task.retries.put(retryKey, run);
            var capture = stream.recovery().audit();
            if (capture != null) {
                if (state.editor != null) capture.bindConversation(state.view.sessionId());
                capture.acceptRequest();
            }
            try {
                if (scene(state.view.scene()) instanceof AiVisualizationScene visual && visual.hasSelectedDraft(state.context))
                    complete(run, AnswerSource.DRAFT_SELECTION, "Confirmed authoring selection.");
                else if (stream instanceof AiRuntimeManage.ToolStreaming tools) tools.send(input, () -> progress(run), text -> append(run, text), step -> toolStep(run, step), failure -> fail(run, failure));
                else ((AiRuntimeManage.Streaming) stream).start(() -> progress(run), text -> append(run, text), () -> complete(run), failure -> fail(run, failure));
            } catch (RuntimeException failure) {
                fail(run, failure);
                // The editor already owns this attempt and can read its terminal event by execution ID.
                if (state.editor == null || task.synchronousHistory || state.closed || !"FAILED".equals(run.status)) throw failure;
            }
            return execution(run, state.single);
        } catch (RuntimeException failure) { state.executing.set(false); throw failure; }
    }
    private void delegateDataReview(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                    AiVisualizationScene.DataReview review, String content) {
        var options = new OpenAiChatOptions();
        options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
        var prompt = new Prompt(List.of(new SystemMessage(review.instruction()), new UserMessage(review.input())), options);
        var buffer = new StringBuilder();
        stream.reviewData(prompt, stream.deadline() - 2000, () -> progress(run), delta -> {
            if (buffer.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
            buffer.append(delta);
        }, () -> {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                try {
                    authorized(run.state, () -> { run.stream.verifyDelivery(); return null; });
                    progress(run);
                    Result reviewed = review.merge().apply(buffer.toString());
                    var layout = scene.creationLayout(run.state.context, run.task.request.text(), content, reviewed);
                    if (layout == null) complete(run, AnswerSource.MODEL_TEXT, null, reviewed);
                    else delegateLayout(run, stream, layout);
                } catch (RuntimeException failure) {
                    fail(run, failure);
                }
            }
        }, failure -> fail(run, failure));
    }

    private void delegateLayout(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene.CreationLayout layout) {
        var options = new OpenAiChatOptions();
        options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
        var prompt = new Prompt(List.of(new SystemMessage(layout.instruction()), new UserMessage(layout.input())), options);
        var buffer = new StringBuilder();
        Runnable accept = () -> {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                try {
                    Result arranged = layout.merge().apply(buffer.toString());
                    complete(run, AnswerSource.MODEL_TEXT, null, arranged);
                } catch (AiConversationScene.InvalidAnswer invalid) {
                    finishLayoutFailure(run, layout, invalid);
                }
            }
        };
        try {
            // Leave time to deliver the already validated content if the optional layout stage times out.
            stream.delegate(prompt, stream.deadline() - 2000, () -> progress(run), delta -> {
                if (buffer.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
                buffer.append(delta);
            }, accept, failure -> finishLayoutFailure(run, layout, failure));
        } catch (RuntimeException failure) {
            finishLayoutFailure(run, layout, failure);
        }
    }

    private void finishLayoutFailure(Run run, AiVisualizationScene.CreationLayout layout, Throwable failure) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            String code = failure instanceof AiConversationScene.InvalidAnswer ? "response_invalid"
                    : failure instanceof AiErrors.Failure known ? known.safeCode() : null;
            if (code == null || !Set.of("response_invalid", "timeout", "input_limit", "output_limit", "step_limit", "concurrency",
                    "connection_failed", "provider_rate_limit", "provider_unavailable", "upstream_failed", "unsupported").contains(code)) {
                fail(run, failure);
                return;
            }
            try {
                progress(run);
                authorized(run.state, () -> { run.stream.verifyDelivery(); return null; });
                var fallback = layout.fallback().get();
                var recovery = run.stream.recovery();
                recovery.execute("TOOL", run.stream.deadline(), () -> progress(run), () -> true, () ->
                        recovery.tool(UUID.randomUUID().toString(), "use_default_creation_layout", Map.of("reason", code),
                                () -> AiToolProtocol.result(Map.of("status", "FALLBACK", "layout", fallback.mode()))));
                complete(run, AnswerSource.MODEL_TEXT, null, fallback.result());
            } catch (RuntimeException denied) {
                fail(run, denied);
            }
        }
    }

    private void discardText(Run old, boolean keepToolEvents) {
        old.question = null;
        old.text = new StringBuilder();
        old.events = new ArrayList<>(old.events.stream()
                .filter(event -> !"TEXT".equals(event.type()) && (keepToolEvents || event.tool() == null)).toList());
    }
    public Events events(String id, String execution, long after) {
        State state = owned(id, null, null, execution);
        return events(state, execution, after, true);
    }

    private State ownedEditor(String id, String editor, Long socketActor) {
        if (editor == null) throw AiErrors.error("forbidden");
        State state = owned(id, editor, socketActor, null);
        if (state.editor == null) throw AiErrors.error("forbidden");
        return state;
    }

    public void status(String id, String editor) {
        State state = ownedEditor(id, editor, null);
        synchronized (state) {
            check(state);
            // Resource checks can cross the offline deadline. Neither lease is renewed by this read.
            requireLive(state);
        }
    }

    /** Only an authenticated HTTP request may attach a socket to an editor and its protected history. */
    public void bindEditor(String id, String editor, long actor, EditorBinding binding) {
        State state = ownedEditor(id, editor, actor);
        synchronized (state) {
            check(state);
            if (!binding.connected.getAsBoolean()) throw AiErrors.error("editor_disconnected");
            synchronized (state.editor) {
                // Authentication may have crossed the deadline. Check under the same lock as replacement.
                requireLive(state);
                if (binding.order < state.editor.lastConnection || binding.state != null && binding != state.editor.binding)
                    throw AiErrors.error("editor_disconnected");
                binding.state = state;
                state.editor.lastConnection = binding.order;
                state.editor.binding = binding;
            }
        }
    }

    public interface Delivery {
        Events read(long after, boolean heartbeat, java.util.function.BooleanSupplier authenticated);
        void renewLease();
    }

    /** Bind from the authorized HTTP request. Subsequent delivery uses only that verified owner and resource. */
    public Delivery subscribe(String id, String execution, String editor, long actor, long after) {
        State state = owned(id);
        synchronized (state) {
            if (!Objects.equals(state.owner.actor(), actor) || !Objects.equals(state.view.editorId(), editor))
                throw AiErrors.error("forbidden");
            Run run = run(state, execution);
            if (after < 0 || after > run.sequence) throw AiErrors.error("invalid");
            check(state);
            return new Delivery() {
                @Override public Events read(long cursor, boolean heartbeat, java.util.function.BooleanSupplier authenticated) {
                    synchronized (state) {
                        if (state.closed) throw AiErrors.error("scope_changed");
                        if (!heartbeat && cursor == run.sequence && "RUNNING".equals(run.status)) return null;
                        if (!authenticated.getAsBoolean()) throw AiErrors.error("forbidden");
                        return events(state, execution, cursor, run.leaseMillis != EDITOR_GRACE_MILLIS);
                    }
                }
                @Override public void renewLease() {
                    synchronized (state) {
                        long now = System.currentTimeMillis();
                        if (run.leaseMillis == EDITOR_GRACE_MILLIS && now < run.lease && "RUNNING".equals(run.status))
                            run.lease = now + run.leaseMillis;
                    }
                }
            };
        }
    }

    private Events events(State state, String execution, long after, boolean renewLease) {
        synchronized (state) {
            Run run = run(state, execution);
            if (after < 0 || after > run.sequence) throw AiErrors.error("invalid");
            try {
                authorized(state, () -> {
                    // Failed/cancelled attempts retain their safe task identity for explicit new attempts.
                    // Delivery verification already authorizes this conversation through the runtime feature.
                    if (Set.of("RUNNING", "COMPLETED").contains(run.status)) run.stream.verifyDelivery();
                    else check(state);
                    return null;
                });
            } catch (RuntimeException failure) {
                if (permissionReadConflict(failure)) throw failure;
                if (failure instanceof AiErrors.Failure known && Set.of("conflict", "disabled", "organization_disabled", "model_unavailable", "configuration_unavailable").contains(known.safeCode())) {
                    if (!"RUNNING".equals(run.status)) throw failure;
                    run.text = new StringBuilder(); run.events.clear(); run.deferredTools.clear(); run.steps.clear(); run.suggestions.clear(); run.result = null;
                    terminate(run, "FAILED", known.safeCode());
                } else { invalidate(state); throw failure; }
            }
            long now = System.currentTimeMillis();
            enforceDeadline(run, now);
            if (renewLease) run.lease = now + run.leaseMillis;
            return view(run, after);
        }
    }
    public Tool toolDetail(String id, String execution, long sequence) {
        State state = owned(id);
        synchronized (state) {
            Run run = run(state, execution);
            authorized(state, () -> {
                if (Set.of("RUNNING", "COMPLETED").contains(run.status)) run.stream.verifyDelivery();
                else check(state);
                return null;
            });
            Tool detail = run.deferredTools.get(sequence);
            if (detail == null) throw AiErrors.error("invalid");
            return detail;
        }
    }
    public Events stop(String id, String execution) {
        State state = owned(id);
        synchronized (state) {
            Run run = run(state, execution);
            // Ownership is enough to clean up one's execution even after resource permission was lost.
            terminate(run, "CANCELLED", "cancelled", "USER_CANCELLED");
            try { authorized(state, () -> { check(state); return null; }); }
            catch (RuntimeException failure) { invalidate(state); throw failure; }
            return view(run, run.cursorBeforeTermination);
        }
    }
    private Run run(State state, String execution) {
        requireLive(state);
        Run run = state.runs.get(execution); if (run == null) throw AiErrors.error("forbidden"); return run;
    }
    private Events view(Run run, long after) {
        var session = run.state.view;
        return new Events(session.sessionId(), run.stream.executionId(), session.contextVersion(), run.status, run.sequence,
                run.events.stream().filter(event -> event.sequence() > after).toList(), run.result, run.task.id, run.attemptId, run.attemptNumber,
                run.sourceAttemptId, retryEligible(run), recoveryProgress(run), run.metering,
                "RUNNING".equals(run.status) ? List.of() : run.suggestions.entrySet().stream()
                        .map(entry -> visibleSuggestion(entry.getKey(), entry.getValue().id())).toList());
    }
    private Result visibleSuggestion(Result result, String candidateId) {
        var field = result.calcField();
        if (field == null || field.boundExpression() == null) return result.asCandidate(candidateId, "");
        var visible = new CalcFieldSuggestion(field.expression(), field.name(), field.groupType(), field.deType(),
                field.validation(), field.reason(), null, field.function());
        return new Result(result.type(), "", result.sql(), result.resourceId(), result.resourceName(), result.resourceVersion(),
                result.editorId(), result.draftVersion(), result.evidence(), visible, candidateId);
    }
    /** Checks authority and the immutable source revision; the editor still performs its own draft CAS. */
    public Result checkApplication(String id, String execution, Application request) {
        State state = owned(id);
        synchronized (state) {
            authorized(state, () -> { check(state); return null; });
            if (request == null || !Objects.equals(request.contextVersion(), state.view.contextVersion())
                    || !Objects.equals(request.draftVersion(), state.view.draftVersion())) throw AiErrors.error("scope_changed");
            Result result = applicationResult(state, execution, request.candidateId());
            if (request.targetResourceId() == null && request.targetIsCross() != null) throw AiErrors.error("invalid");
            boolean differentSource = request.targetResourceId() != null && !request.targetResourceId().equals(state.context.resourceId());
            boolean targetCross = request.targetIsCross() == null ? !differentSource && state.context.isCross() : request.targetIsCross();
            if (differentSource || targetCross != state.context.isCross()) {
                authorized(state, () -> {
                    scene(state.view.scene()).authorizeCopyTarget(request.targetResourceId(), targetCross);
                    return null;
                });
            }
            return result;
        }
    }
    /** Author modifications are checked against the exact execution and its live, server-owned catalog. */
    public AiVisualizationDtos.Plan validateVisualizationApplication(AiVisualizationDtos.Proof proof, String action,
                                                                      String canvasType, String resourceId, AiVisualizationDtos.Plan plan) {
        return withVisualizationApplication(proof, action, canvasType, resourceId, plan, validated -> validated);
    }

    public <T> T withVisualizationApplication(AiVisualizationDtos.Proof proof, String action, String canvasType,
            String resourceId, AiVisualizationDtos.Plan plan, Function<AiVisualizationDtos.Plan, T> operation) {
        if (proof == null || proof.sessionId() == null || proof.executionId() == null) throw AiErrors.error("invalid");
        State state = owned(proof.sessionId());
        synchronized (state) {
            if (!(scene(state.view.scene()) instanceof AiVisualizationScene visualization)
                    || state.active != null && "RUNNING".equals(state.active.status))
                throw AiErrors.error("scope_changed");
            checkApplication(proof.sessionId(), proof.executionId(), new Application(proof.contextVersion(), proof.draftVersion()));
            Run run = run(state, proof.executionId());
            if (run.task.latest != run || run.task.historyVersion != state.historyVersion) throw AiErrors.error("scope_changed");
            return authorized(state, () -> {
                var validated = visualization.validateApplication(state.context, action, canvasType, resourceId, plan, run.result.visualization());
                T result = operation.apply(validated);
                run.visualizationApplicationChecked = true;
                return result;
            });
        }
    }
    private Result applicationResult(State state, String execution, String candidateId) {
        Run run = run(state, execution);
        run.stream.verifyDelivery();
        if (candidateId == null) {
            if (!"COMPLETED".equals(run.status) || run.result == null || !scene(state.view.scene()).applicable(run.result))
                throw AiErrors.error("invalid");
            return run.result;
        }
        if ("RUNNING".equals(run.status)) throw AiErrors.error("invalid");
        return run.suggestions.entrySet().stream()
                .filter(entry -> entry.getValue().id().equals(candidateId))
                .findFirst()
                .map(entry -> entry.getKey().asCandidate(entry.getValue().id(), ""))
                .orElseThrow(() -> AiErrors.error("invalid"));
    }
    private AiConversationScene.Context verifySuggestionReference(State continuation, SuggestionReference reference) {
        if (reference == null) return null;
        if (continuation == null || !"dataset-sql".equals(continuation.view.scene())
                || reference.sessionId() == null || reference.sessionId().isBlank()
                || reference.executionId() == null || reference.executionId().isBlank()) throw AiErrors.error("invalid");
        var original = owned(reference.sessionId(), continuation.view.editorId(), null, null);
        synchronized (original) {
            if (original.editor != continuation.editor) throw AiErrors.error("forbidden");
            check(original);
            if (applicationResult(original, reference.executionId(), reference.candidateId()).sql() == null)
                throw AiErrors.error("invalid");
            return original.context;
        }
    }
    /** Parsing only fills a bounded private buffer; event delivery/history commit always verify current authority. */
    private void progress(Run run) {
        if (run.state.closed || !"RUNNING".equals(run.status)) throw AiErrors.error("cancelled");
        long now = System.currentTimeMillis();
        String expired = expiryReason(run, now);
        if (expired != null) throw AiErrors.error(expired);
        if (run.state.expired()) throw AiErrors.error("scope_changed");
    }
    private void append(Run run, String text) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            progress(run);
            if (run.events.size() >= 20000 || run.modelTextLength + text.length() > 262144) throw AiErrors.error("response_invalid");
            run.modelTextLength += text.length();
            run.modelTextPresent |= !text.isBlank();
            if (!run.controlledOutput) {
                run.text.append(text);
                if (!scene(run.state.view.scene()).structuredAnswer())
                    run.events.add(new Event(++run.sequence, "TEXT", text, null));
            }
        }
    }
    private enum AnswerSource { MODEL_TEXT, TOOL_RESULT, REQUEST_LIMIT, DRAFT_SELECTION }
    private void complete(Run run) {
        if (scene(run.state.view.scene()) instanceof AiVisualizationReadScene reading
                && reading.plansAnalysis(run.state.context) && run.stream instanceof AiRuntimeManage.Streaming stream) {
            delegateAnalysis(run, stream, reading);
            return;
        }
        complete(run, AnswerSource.MODEL_TEXT, null);
    }

    private void delegateAnalysis(Run run, AiRuntimeManage.Streaming stream, AiVisualizationReadScene reading) {
        try {
            String selection;
            synchronized (run.state) {
                progress(run);
                selection = run.text.toString();
            }
            // Keep native aggregation outside the session monitor so cancelling a read stays responsive.
            var analysis = authorized(run.state, () -> {
                stream.verifyDelivery();
                var view = run.state.view;
                var task = reading.analyze(run.state.context, selection, run.task.request.text(), view.editorId(),
                        view.draftVersion(), run.task.editorLocale, () -> progress(run));
                stream.verifyDelivery();
                return task;
            });
            var options = new OpenAiChatOptions();
            options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
            var prompt = new Prompt(List.of(new SystemMessage(analysis.instruction()), new UserMessage(analysis.input())), options);
            var body = new StringBuilder();
            stream.delegate(prompt, stream.deadline(), () -> progress(run), delta -> {
                if (body.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
                body.append(delta);
            }, () -> {
                try {
                    var result = analysis.finish().apply(body.toString());
                    complete(run, AnswerSource.MODEL_TEXT, null, result);
                } catch (RuntimeException failure) {
                    fail(run, failure);
                }
            }, failure -> fail(run, failure));
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    private void complete(Run run, AnswerSource source, String finalText) {
        complete(run, source, finalText, null);
    }

    /** Resume the same execution with the validated draft; application and replay use this exact result. */
    private void complete(Run run, AnswerSource source, String finalText, Result prepared) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            try {
                authorized(run.state, () -> { run.stream.verifyDelivery(); return null; });
                progress(run);
                if (source == AnswerSource.MODEL_TEXT && !run.modelTextPresent) throw AiErrors.error("response_invalid");
                var target = run.state.view;
                var scene = scene(target.scene());
                String modelAnswer = run.controlledOutput ? "" : finalText != null && scene.editorConversation() ? finalText : run.text.toString();
                // Visualization result decoding can resolve permission-scoped native resources (e.g. a named material).
                // The worker has no Servlet identity. Resolve those inputs under the same owner as delivery and apply.
                Supplier<Result> decode = () -> scene.result(run.state.context, modelAnswer, run.resultTools, target.editorId(), target.draftVersion());
                Result result = prepared;
                if (result == null) {
                    result = scene instanceof AiVisualizationScene ? authorized(run.state, decode) : decode.get();
                    if (source == AnswerSource.MODEL_TEXT && scene instanceof AiVisualizationScene visual
                            && run.stream instanceof AiRuntimeManage.Streaming streaming) {
                        var review = visual.dataReview(run.state.context, run.task.request.text(), result);
                        if (review != null) {
                            delegateDataReview(run, streaming, visual, review, modelAnswer);
                            return;
                        }
                        var layout = visual.creationLayout(run.state.context, run.task.request.text(), modelAnswer, result);
                        if (layout != null) {
                            delegateLayout(run, streaming, layout);
                            return;
                        }
                    }
                }
                String answer = modelAnswer;
                var confirmed = run.suggestions.get(result.asCandidate(null, ""));
                if (run.controlledOutput) {
                    answer = scene.editorAnswer(run.state.context, run.task.request.text(),
                            scene.applicable(result), run.resultTools, run.task.editorLocale);
                    result = result.asCandidate(result.candidateId(), answer);
                }
                if (source == AnswerSource.REQUEST_LIMIT && (!scene.applicable(result) || scene.editorConversation()
                        && (confirmed == null || confirmed.modelRequest() != run.stream.recovery().usage().modelRequests()))) {
                    terminate(run, "FAILED", "step_limit");
                    return;
                }
                boolean editorRetry = run.sourceAttemptId != null && scene(run.state.view.scene()).editorConversation();
                boolean recordHistory = !run.state.single && (run.state.retired ? editorRetry : run.task.historyVersion == run.state.historyVersion);
                if (run.state.single || recordHistory) {
                    run.state.history.clear();
                    run.state.toolHistory.clear();
                }
                if (recordHistory) {
                    // A retry can finish after this editor has moved to another question. Rebuild
                    // its branch from the original task, including the answer to which a user can reply.
                    if (run.task.synchronousHistory) {
                        run.task.editorDialogue.original().forEach(message -> run.state.history.add(chatMessage(message)));
                        run.state.history.add(new UserMessage(run.task.request.text()));
                        run.state.history.add(new AssistantMessage(run.controlledOutput ? answer : Objects.toString(finalText, run.text.toString())));
                    } else if (run.stream instanceof AiRuntimeManage.ToolStreaming && scene(run.state.view.scene()).editorConversation()) {
                        run.state.toolHistory.addAll(run.task.editorDialogue.original());
                        run.state.toolHistory.add(AiToolProtocol.Message.text("user", run.task.request.text()));
                        run.state.toolHistory.add(AiToolProtocol.Message.text("assistant", answer));
                    } else if (run.stream instanceof AiRuntimeManage.ToolStreaming) {
                        var completed = new ArrayList<>(run.transcript);
                        completed.set(run.task.input.messages().size() - 1, AiToolProtocol.Message.text("user", run.question));
                        run.state.toolHistory.addAll(completed.stream().filter(message -> !"system".equals(message.role())).toList());
                    } else {
                        var original = run.task.prompt.getInstructions();
                        if (run.task.editorDialogue == null) run.state.history.addAll(original.subList(1, original.size() - 1));
                        else run.task.editorDialogue.original().forEach(message -> run.state.history.add(chatMessage(message)));
                        run.state.history.add(new UserMessage(run.task.request.text()));
                        run.state.history.add(new AssistantMessage(run.controlledOutput ? answer : run.text.toString()));
                    }
                    run.state.selectedSuggestion = run.task.selectedSuggestion;
                    run.state.retryContinuation = editorRetry ? run.stream.executionId() : null;
                    run.task.historyVersion = ++run.state.historyVersion;
                }
                run.state.turns++;
                run.result = confirmed == null ? result : result.asCandidate(confirmed.id(), answer);
                terminate(run, "COMPLETED", null);
            } catch (RuntimeException failure) { fail(run, failure); }
        }
    }

    /** Attribute historical messages without promoting stale metadata to the current tool scope. */
    private String instruction(State state, int omitted) {
        var business = scene(state.view.scene());
        String instructions = business.instruction(state.context);
        var shared = business.sharedPrompt();
        if (shared != null) {
            String locale = LocaleContextHolder.getLocale().toLanguageTag();
            instructions = shared.text + "\n"
                    + AiPromptResources.section("conversation.md", "editorLocale").formatted(locale) + "\n\n" + instructions;
        }
        if (state.suggestionOrigin != null)
            instructions += "\n" + AiToolProtocol.result(Map.of("suggestionOrigin", targetData(state.suggestionOrigin)));
        if (state.historyTargets.isEmpty()) return instructions;
        var ranges = new ArrayList<Map<String, Object>>();
        int start = 0;
        for (var target : state.historyTargets) {
            if (target.endExclusive() > omitted) ranges.add(Map.of("fromInclusive", Math.max(0, start - omitted),
                    "toExclusive", target.endExclusive() - omitted, "target", targetData(target.context())));
            start = target.endExclusive();
        }
        if (business.editorConversation() || shared == AiConversationScene.SharedPrompt.VISUALIZATION) {
            return instructions + "\n" + AiToolProtocol.result(Map.of("currentTarget", targetData(state.context), "historicalTargets", ranges));
        }
        String stateSection = state.context.editorResource() != null ? "manualPreview"
                : state.context.resourceId().isBlank() ? "unselected" : "selected";
        // Compatible providers require system instructions ahead of the dialogue history.
        return instructions + "\n" + AiPromptResources.section("conversation.md", "history").formatted(
                AiToolProtocol.result(ranges), AiToolProtocol.result(targetData(state.context)),
                AiPromptResources.section("conversation.md", stateSection));
    }
    private static Map<String, String> targetData(AiConversationScene.Context context) {
        var target = new LinkedHashMap<>(Map.of("selection", context.resourceId().isBlank() ? "NONE" : "SELECTED",
                "resourceId", context.resourceId(), "resourceName", Objects.toString(context.resourceName(), ""),
                "resourceVersion", Objects.toString(context.revision(), ""),
                "executionMode", context.isCross() ? "Calcite" : "single-source"));
        if (context.editorResource() != null) {
            target.put("basis", "MANUAL_PREVIEW");
            target.put("editorResourceId", context.editorResource().id());
            target.put("editorMode", context.editorResource().isCross() ? "Calcite" : "single-source");
        }
        return target;
    }
    private EditorDialogue editorDialogue(State state, String question) {
        if (!scene(state.view.scene()).editorConversation()) return null;
        var original = state.toolHistory.isEmpty() ? state.history.stream()
                .map(message -> AiToolProtocol.Message.text(message.getMessageType().getValue(), message.getText())).toList() : state.toolHistory;
        return EditorDialogue.project(original, question, index -> {
            for (var target : state.historyTargets) if (index < target.endExclusive()) return target.context().resourceId();
            return state.context.resourceId();
        });
    }
    private static Message chatMessage(AiToolProtocol.Message message) {
        return "user".equals(message.role()) ? new UserMessage(message.content()) : new AssistantMessage(message.content());
    }
    private ArrayList<Message> promptHistory(State state, EditorDialogue dialogue) {
        var messages = new ArrayList<Message>();
        messages.add(new SystemMessage(instruction(state, dialogue == null ? 0 : dialogue.omitted())));
        if (dialogue == null) messages.addAll(state.history);
        else dialogue.recent().forEach(message -> messages.add(chatMessage(message)));
        return messages;
    }
    private static Map<String, Object> selection(State state, Turn request) {
        var basis = request.generationBasis();
        if (basis == null || basis.kind() != BasisKind.SUGGESTION) return state.selectedSuggestion;
        var selected = new LinkedHashMap<String, Object>();
        selected.put("number", basis.number());
        if (basis.candidateNumber() != null) selected.put("candidateNumber", basis.candidateNumber());
        var origin = state.suggestionOrigin == null ? state.context : state.suggestionOrigin;
        selected.put("resourceId", origin.resourceId());
        if ("dataset-sql".equals(state.view.scene())) selected.put("target", targetData(origin));
        String text = Objects.toString(state.opening.sql(), "");
        // Very large suggestions remain selectable in full as the current basis.
        if (text.length() <= 2048) selected.put("text", text);
        else selected.put("textOmitted", true);
        return Map.copyOf(selected);
    }
    private String currentQuestion(State state, Turn request, EditorDialogue dialogue) {
        String question = request.text();
        var scene = scene(state.view.scene());
        if (scene.editorConversation()) {
            var envelope = new LinkedHashMap<String, Object>();
            var basis = request.generationBasis();
            if (basis != null) {
                if (basis.kind() == null || (basis.kind() == BasisKind.SUGGESTION
                        ? basis.number() == null || basis.number() < 1 || basis.number() > MAX_TURNS : basis.number() != null))
                    throw AiErrors.error("invalid");
                if (basis.candidateNumber() != null && (basis.kind() != BasisKind.SUGGESTION
                        || basis.candidateNumber() < 1)) throw AiErrors.error("invalid");
                envelope.put("generationBasis", basis);
            }
            if (!state.selectedSuggestion.isEmpty() && (basis == null || basis.kind() != BasisKind.NONE))
                envelope.put("selectedSuggestion", state.selectedSuggestion);
            if (dialogue.omitted() > 0) envelope.put("earlierDialogue", dialogue.notes());
            if (!envelope.isEmpty()) {
                envelope.put("currentTarget", targetData(state.context));
                envelope.put("userMessage", question);
                try { return JSON.writeValueAsString(envelope); }
                catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("invalid"); }
            }
        }
        if (request.generationBasis() != null && !scene.editorConversation()) throw AiErrors.error("invalid");
        if (state.historyTargets.isEmpty()) return question;
        try { return JSON.writeValueAsString(Map.of("currentTarget", targetData(state.context), "userMessage", question)); }
        catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("invalid"); }
    }
    private AiToolProtocol.Input toolInput(State state, String system, String question, List<AiToolProtocol.Definition> definitions, EditorDialogue dialogue) {
        var messages = new ArrayList<AiToolProtocol.Message>();
        messages.add(AiToolProtocol.Message.text("system", system));
        // A session's text-only synchronous history remains compatible when its first tool run starts.
        if (dialogue != null) messages.addAll(dialogue.recent());
        else if (state.toolHistory.isEmpty()) for (Message message : state.history)
            messages.add(AiToolProtocol.Message.text(message.getMessageType().getValue(), message.getText()));
        else messages.addAll(state.toolHistory);
        messages.add(AiToolProtocol.Message.text("user", question));
        return new AiToolProtocol.Input(messages, definitions);
    }
    @Override public void authorizeToolInput(AiExecutionContext context, AiToolProtocol.Input input) {
        authorize(context);
        State state = sessions.get(context.scope().reference());
        if (state == null) throw AiErrors.error("scope_changed");
        if (!state.single && scene(state.view.scene()).editorConversation() && input.tools().equals(List.of(EditorStepSearch.TOOL))) return;
        // An older task can be retried with the original tool set even after new answers were recorded.
        if (!scene(state.view.scene()).tools(state.context).equals(input.tools()) && !availableTools(state).equals(input.tools()))
            throw AiErrors.error("scope_changed");
    }
    private List<AiToolProtocol.Definition> availableTools(State state) {
        var scene = scene(state.view.scene());
        var business = scene.tools(state.context);
        if (state.single || scene.structuredAnswer() || !scene.editorConversation() || business.isEmpty() && state.stepHistory.size() == 0) return business;
        var tools = new ArrayList<>(business);
        tools.add(EditorStepSearch.TOOL);
        return tools;
    }
    private void toolEvent(Run run, AiToolProtocol.Call call, String status, Map<String, String> arguments, String result, String error) {
        synchronized (run.state) {
            progress(run);
            if (run.events.size() >= 20000) throw AiErrors.error("output_limit");
            var scene = scene(run.state.view.scene());
            var tool = new Tool(call.id(), call.name(), status, arguments, result);
            run.lastTool = call.name();
            String proposed = scene.proposedContent(call.name(), arguments);
            if (proposed != null) run.proposedContent = proposed;
            if (result != null && "SUCCEEDED".equals(status)) run.resultTools.add(tool);
            long sequence = ++run.sequence;
            if (scene.editorConversation()) {
                String visibleId = run.controlledOutput ? String.valueOf(run.toolSteps) : call.id();
                var visibleArguments = run.controlledOutput ? Map.<String, String>of() : arguments;
                run.steps.put(visibleId, new AiConversationScene.HistoricalStep(run.toolSteps, call.id(), call.name(),
                        status, arguments, result, error));
                String visible = result == null || run.controlledOutput && !"SUCCEEDED".equals(status)
                        ? null : scene.visibleToolResult(call.name(), result, run.task.editorLocale);
                com.fasterxml.jackson.databind.JsonNode projection = null;
                try { if (visible != null) projection = JSON.readTree(visible); }
                catch (java.io.IOException nonJson) { /* Some tools return plain text. */ }
                String outcome = projection == null ? null : projection.path("status").asText(null);
                Integer fields = null;
                if (projection != null) {
                    if (run.controlledOutput && projection.path("fieldCount").isInt()) fields = projection.path("fieldCount").intValue();
                    else if (projection.path("fields").isArray()) fields = projection.path("fields").size();
                }
                tool = new Tool(visibleId, call.name(), status, visibleArguments, visible, null, outcome, run.toolSteps, fields);
                if (visible != null && visible.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > INLINE_TOOL_RESULT_BYTES) {
                    run.deferredTools.put(sequence, tool);
                    tool = new Tool(visibleId, call.name(), status, visibleArguments, null, sequence, outcome, run.toolSteps, fields);
                }
            }
            run.events.add(new Event(sequence, "TOOL", null, error, tool));
        }
    }
    private void toolStep(Run run, AiToolProtocol.Step step) {
        try {
            var stream = (AiRuntimeManage.ToolStreaming) run.stream;
            progress(run);
            authorized(run.state, () -> { check(run.state); stream.verifyStep(); return null; });
            if (step.calls().isEmpty()) {
                synchronized (run.state) { progress(run); run.transcript.add(AiToolProtocol.Message.assistant(step)); }
                complete(run, AnswerSource.MODEL_TEXT, step.text()); return;
            }
            var scene = scene(run.state.view.scene());
            boolean formulaBatch;
            List<PreparedCall> requests;
            synchronized (run.state) {
                progress(run);
                int count = step.calls().size();
                formulaBatch = count > 1 && scene.usesProposalAlternatives(step.calls());
                requests = prepareCalls(run, stream, scene, step.calls(), formulaBatch);
            }
            var results = new HashMap<String, String>();
            boolean clarification = false;
            boolean finish = false;
            for (var request : requests) {
                // The first call was authorized at receipt. Recheck before even exposing the next tool's STARTED event.
                if (!results.isEmpty())
                    authorized(run.state, () -> { check(run.state); stream.verifyStep(); return null; });
                String result = request.feedback();
                if (clarification) result = AiToolProtocol.result(Map.of("status", "DEFERRED"));
                if (result == null) {
                    var outcome = executeTool(run, stream, scene, request, formulaBatch);
                    // Reselecting a retained failure has no new invocation or transcript entry.
                    if (outcome == null) { complete(run, AnswerSource.TOOL_RESULT, ""); return; }
                    result = outcome.modelResult();
                    finish |= outcome.terminal();
                    if (formulaBatch && !AiToolProtocol.invalidResult(result)) {
                        // Stop on a dataset preview error shared by the remaining candidates.
                        if (scene.retainToolFailure(request.call().name(), result)) { complete(run, AnswerSource.TOOL_RESULT, ""); return; }
                        synchronized (run.state) {
                            progress(run);
                            var target = run.state.view;
                            var candidate = scene.result(run.state.context, "", List.of(run.resultTools.getLast()), target.editorId(), target.draftVersion());
                            if (scene.applicable(candidate)) { complete(run, AnswerSource.TOOL_RESULT, ""); return; }
                        }
                        // Return the choices to the model, pairing every remaining, unexecuted call with a deferral.
                        clarification = true;
                    }
                } else {
                    stream.result(result);
                }
                results.put(request.call().id(), result);
            }
            synchronized (run.state) {
                progress(run);
                run.transcript.add(AiToolProtocol.Message.assistant(step));
                for (var call : step.calls())
                    run.transcript.add(AiToolProtocol.Message.result(call, results.get(call.id())));
            }
            if (finish || formulaBatch && !clarification) { complete(run, AnswerSource.TOOL_RESULT, ""); return; }
            // The previous response/permit is already closed. Enqueue the next step, without waiting on this worker.
            var input = new AiToolProtocol.Input(run.transcript, run.task.input.tools());
            stream.send(input, () -> progress(run), text -> append(run, text), next -> toolStep(run, next), failure -> fail(run, failure));
        } catch (RuntimeException failure) { fail(run, failure); }
    }
    private record PreparedCall(AiToolProtocol.Call call, AiToolProtocol.Definition definition,
                                Map<String, String> arguments, String canonical, String feedback) {}

    /** Check the whole response before any of its tools touch business metadata. Called under the state lock. */
    private List<PreparedCall> prepareCalls(Run run, AiRuntimeManage.ToolStreaming stream, AiConversationScene scene,
                                             List<AiToolProtocol.Call> calls, boolean formulaBatch) {
        var prepared = new ArrayList<PreparedCall>(calls.size());
        for (var call : calls) {
            // Unexecuted corrections and deferrals can reuse an ID. An actual execution owns it for this attempt.
            if (run.toolIds.contains(call.id())) throw AiErrors.error("duplicate_tool_call");
            var definition = run.task.input.tools().stream().filter(tool -> tool.name().equals(call.name()))
                    .findFirst().orElseThrow(() -> AiErrors.error("unsupported"));
            Map<String, String> arguments;
            try { arguments = AiToolProtocol.arguments(definition, call); }
            catch (AiErrors.Failure malformed) {
                if (formulaBatch || !"invalid".equals(malformed.safeCode())) throw malformed;
                String feedback = AiToolProtocol.correction(call, stream.recovery(), run.invalidRequests);
                prepared.add(new PreparedCall(call, definition, Map.of(), null, feedback));
                continue;
            }
            String canonical = call.name() + ":" + new TreeMap<>(arguments);
            String feedback = null;
            if (formulaBatch && (definition.retrySafety() != AiToolProtocol.RetrySafety.READ_ONLY || scene.proposedContent(call.name(), arguments) == null))
                throw AiErrors.error("unsupported");
            if (!formulaBatch && calls.size() > 1 && (definition.retrySafety() != AiToolProtocol.RetrySafety.READ_ONLY
                    || scene.proposedContent(call.name(), arguments) != null)) {
                // A proposal submitted alongside a read cannot have incorporated that read's result.
                feedback = AiToolProtocol.result(Map.of("status", "DEFERRED", "message",
                        AiPromptResources.section("conversation.md", "deferredCall")));
            }
            if (feedback == null && !run.retainedFailures.containsKey(canonical)) {
                if (formulaBatch) {
                    if (run.toolRequests.contains(canonical)) throw AiErrors.error("duplicate_tool_call");
                } else {
                    if (!run.toolRequests.add(canonical)) throw AiErrors.error("duplicate_tool_call");
                    run.toolIds.add(call.id());
                }
            }
            prepared.add(new PreparedCall(call, definition, arguments, canonical, feedback));
        }
        if (!formulaBatch && calls.size() > 1) prepared.sort(Comparator.comparingInt(request -> scene.toolBatchOrder(request.call().name())));
        return prepared;
    }

    private record CompletedCall(String modelResult, boolean terminal) {}

    private CompletedCall executeTool(Run run, AiRuntimeManage.ToolStreaming stream, AiConversationScene scene, PreparedCall request, boolean formulaBatch) {
        var call = request.call();
        var arguments = request.arguments();
        var definition = request.definition();
        String canonical = request.canonical();
        AiConversationScene.ToolExecution tools;
        synchronized (run.state) {
            progress(run);
            tools = run.tools;
            Tool previous = run.retainedFailures.get(canonical);
            if (previous != null) {
                run.resultTools.add(previous);
                if (formulaBatch) {
                    String feedback = scene.modelToolResult(previous.name(), previous.result());
                    stream.result(feedback);
                    return new CompletedCall(feedback, false);
                }
                return null;
            }
            if (formulaBatch) {
                // Later alternatives may be skipped after a pass or clarification. Reserve only actual executions.
                run.toolIds.add(call.id());
                run.toolRequests.add(canonical);
            }
            run.toolSteps++;
        }
        toolEvent(run, call, "STARTED", arguments, null, null);
        String result = null;
        String modelResult;
        boolean finish = false;
        boolean retained;
        boolean recorded = false;
        try {
            if (definition.retrySafety() == AiToolProtocol.RetrySafety.UNKNOWN) run.replayUnsafe = true;
            java.util.function.Supplier<String> execute = () -> authorized(run.state, () -> {
                progress(run); check(run.state); stream.verifyStep();
                toolEvent(run, call, "RUNNING", arguments, null, null);
                String value = EditorStepSearch.TOOL.name().equals(call.name())
                        ? AiToolProtocol.result(EditorStepSearch.find(run.state.stepHistory.answers().subList(0, run.task.priorAnswers),
                                scene, arguments))
                        : tools.execute(call.name(), arguments, () -> progress(run), run.stream.deadline());
                progress(run); check(run.state); stream.verifyStep(); return value;
            });
            result = stream.recovery().execute("TOOL", stream.deadline(), () -> progress(run),
                    () -> definition.retrySafety() == AiToolProtocol.RetrySafety.UNKNOWN, () -> stream.recovery().tool(call.id(), call.name(), arguments, execute));
            progress(run);
            if (scene.editorConversation() && scene.proposedContent(call.name(), arguments) != null) {
                synchronized (run.state) {
                    progress(run);
                    var target = run.state.view;
                    // Use the same scene result rules as completion, with evidence as it was at this proposal.
                    var toolsAtProposal = new ArrayList<>(run.resultTools);
                    toolsAtProposal.add(new Tool(call.id(), call.name(), "SUCCEEDED", arguments, result));
                    var candidate = scene.result(run.state.context, "", toolsAtProposal, target.editorId(), target.draftVersion());
                    if (scene.applicable(candidate)) {
                        int modelRequest = stream.recovery().usage().modelRequests();
                        run.suggestions.compute(candidate, (ignored, previous) -> new ConfirmedSuggestion(
                                previous == null ? UUID.randomUUID().toString() : previous.id(), modelRequest));
                        recorded = true;
                        toolEvent(run, call, "SUCCEEDED", arguments, result, null);
                    }
                }
            }
            modelResult = scene.modelToolResult(call.name(), result);
            stream.result(modelResult);
            retained = scene.retainToolFailure(call.name(), result);
            // Alternatives already belong to this reply. Testing another one needs no model correction round.
            if (!formulaBatch && AiToolProtocol.invalidResult(result)) {
                if (!stream.recovery().correct(canonical)) {
                    if (!retained) throw AiErrors.error(scene.invalidToolResultCode(call.name(), result));
                    finish = true;
                }
            } else if (!formulaBatch && retained) finish = true;
        } catch (RuntimeException failure) {
            if (!recorded && (!(failure instanceof AiErrors.Failure known) || !Set.of("forbidden", "scope_changed", "conflict").contains(known.safeCode())))
                toolEvent(run, call, "FAILED", arguments, result, failure instanceof AiErrors.Failure reason ? reason.safeCode() : "upstream_failed");
            if (result == null && definition.retrySafety() == AiToolProtocol.RetrySafety.UNKNOWN) throw AiErrors.error("outcome_unknown");
            throw failure;
        }
        synchronized (run.state) {
            progress(run);
            if (!recorded) toolEvent(run, call, "SUCCEEDED", arguments, result, null);
            if (retained) run.retainedFailures.put(canonical, run.resultTools.getLast());
        }
        return new CompletedCall(modelResult, finish);
    }
    private void fail(Run run, Throwable failure) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            if (failure instanceof AiConversationScene.InvalidAnswer invalid) {
                run.correction = invalid.getMessage();
                failure = AiErrors.error("response_invalid");
            }
            String error = failure instanceof AiErrors.Failure known ? known.safeCode() : "upstream_failed";
            if ("step_limit".equals(error) && run.stream instanceof AiRuntimeManage.ToolStreaming)
                complete(run, AnswerSource.REQUEST_LIMIT, "");
            else if (Set.of("forbidden", "scope_changed").contains(error)) invalidate(run.state);
            else terminate(run, "FAILED", error);
        }
    }
    private void terminate(Run run, String status, String error) {
        terminate(run, status, error, null);
    }
    private void terminate(Run run, String status, String error, String cancellationReason) {
        if (!"RUNNING".equals(run.status)) return;
        var usage = run.stream.recovery().usage();
        run.metering = usage.finish(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - run.startedNanos));
        run.failureCode = error;
        run.cursorBeforeTermination = run.sequence;
        // Model text resumes only after the current tool ends. Use the visible event so a cleared projection stays cleared.
        Tool active = run.events.isEmpty() ? null : run.events.getLast().tool();
        if (error != null && !run.state.closed && active != null && Set.of("STARTED", "RUNNING").contains(active.status())) {
            var ended = new Tool(active.callId(), active.name(), status, active.parameters(), null, null, null, active.stepNumber(), null);
            var step = run.steps.get(active.callId());
            if (step != null)
                run.steps.put(active.callId(), new AiConversationScene.HistoricalStep(step.number(), step.callId(),
                        step.name(), status, step.parameters(), null, error));
            run.events.add(new Event(++run.sequence, "TOOL", null, error, ended));
        }
        if (!run.state.closed && !run.state.single && scene(run.state.view.scene()).editorConversation()) {
            run.state.stepHistory.record(run.stream.executionId(), run.state.context, List.copyOf(run.steps.values()));
        }
        run.steps.clear();
        run.status = status; run.events.add(new Event(++run.sequence, status, null, error, null,
                usage.modelRequests(), usage.maxModelRequests()));
        if (run.task.synchronousHistory) run.state.notifyAll();
        if (run.state.single) run.state.singleFinished = true;
        if (run.state.active == run) { run.state.active = null; run.state.executing.set(false); }
        run.resultTools.clear(); run.tools = null; run.question = null; run.transcript = new ArrayList<>(); run.toolIds.clear(); run.toolRequests.clear(); run.retainedFailures.clear();
        run.stream.finishAudit(status, cancellationReason, "FAILED".equals(status) ? error : null);
        run.stream.close();
    }
    private void invalidate(State state) {
        invalidate(state, false);
    }
    private void invalidate(State state, boolean revoked) {
        invalidate(state, revoked, "SESSION_INVALIDATED");
    }
    private void invalidate(State state, boolean revoked, String cancellationReason) {
        synchronized (state) {
            if (state.closed) return;
            state.endedOffline = !revoked && state.editor != null && state.expired();
            if (state.editor != null) offlineExpiry.put(state.view.sessionId(), state.endedOffline);
            state.closed = true;
            if (state.active != null) terminate(state.active, "CANCELLED", "scope_changed", cancellationReason);
            synchronized (operations) {
                for (OperationKey key : state.operations) {
                    var binding = lookup(key);
                    if (binding != null && binding.state == state) {
                        if (state.editor != null) binding.expiresAt = System.currentTimeMillis() + SESSION_MILLIS;
                        binding.ended = state.endedOffline;
                        binding.state = null;
                        binding.task = null;
                        editorOperations.remove(key, binding);
                    }
                }
                state.operations.clear();
            }
            state.history.clear(); state.toolHistory.clear(); state.historyTargets = List.of(); state.stepHistory = new EditorStepHistory(); state.runs.clear(); state.tasks.clear(); sessions.remove(state.view.sessionId(), state);
        }
    }
    public void cancelOpening(String openKey) {
        key(openKey);
        var key = new OperationKey(identity(), "open", openKey);
        synchronized (sessions) {
            var binding = lookup(key);
            if (binding == null) {
                if (operations.size() >= MAX_SESSIONS * (MAX_TURNS + 1)) throw AiErrors.error("session_capacity");
                operations.put(key, new OperationBinding());
                return;
            }
            State state = binding.state;
            if (state != null && state.editor != null) invalidate(state);
        }
    }
    public void close(String id) {
        close(id, false);
    }
    public void close(String id, boolean userInitiated) {
        synchronized (sessions) {
            try {
                if (sessions.containsKey(id)) {
                    State state = owned(id);
                    invalidate(state, false, userInitiated ? "USER_CANCELLED" : "SESSION_INVALIDATED");
                }
                else {
                    identity();
                    editorRoute.requireOrigin(id);
                }
            } catch (AiErrors.Failure failure) {
                if (!"editor_ended".equals(failure.safeCode())) throw failure;
            }
        }
    }

    @Override public void authorize(AiExecutionContext context) {
        State state = sessions.get(context.scope().reference());
        if (state == null || !Objects.equals(context.scope().permissionVersion(), state.view.contextVersion())
                || !Objects.equals(context.actorId(), state.owner.actor()) || !Objects.equals(context.organizationId(), state.owner.organization())
                || !Objects.equals(context.proxyOrganizationId(), state.owner.proxy())) throw AiErrors.error("forbidden");
        try { authorized(state, () -> { check(state); return null; }); }
        catch (RuntimeException failure) {
            if (!permissionReadConflict(failure)) invalidate(state);
            throw failure;
        }
    }
    @Override public String auditReference(AiExecutionContext context) {
        var state = sessions.get(context.scope().reference());
        if (state == null) throw AiErrors.error("scope_changed");
        return state.view.scene() + ":" + Objects.toString(state.context.resourceId(), "") + "@" + state.context.revision()
                + (state.context.selectedTables() == null ? "" : ":tables=" + state.context.selectedTables());
    }
    @Override public void authorizeInput(AiExecutionContext context, Prompt prompt) { authorize(context); }
    private RuntimeException ended(AiAccess.Identity owner) {
        access.verify(owner, false);
        return AiErrors.error("editor_ended");
    }
    private void requireLive(State state) {
        if (state.closed) throw state.endedOffline ? ended(state.owner) : AiErrors.error("scope_changed");
        if (state.expired()) throw state.editor != null ? ended(state.owner) : AiErrors.error("scope_changed");
    }
    private void check(State state) {
        for (int attempt = 0; ; attempt++) {
            requireLive(state);
            try {
                authorized(state, () -> {
                    if (!same(access.capture(), state.owner)) throw AiErrors.error("forbidden");
                    var scopes = new LinkedHashMap<String, AiConversationScene.Context>();
                    scopes.put(scopeKey(state.context), state.context);
                    if (state.suggestionOrigin != null) scopes.putIfAbsent(scopeKey(state.suggestionOrigin), state.suggestionOrigin);
                    for (var target : state.historyTargets) scopes.putIfAbsent(scopeKey(target.context()), target.context());
                    for (var answer : state.stepHistory.answers()) scopes.putIfAbsent(scopeKey(answer.context()), answer.context());
                    for (var context : scopes.values()) scene(state.view.scene()).authorize(context);
                    return null;
                });
                return;
            } catch (RuntimeException failure) {
                if (permissionReadConflict(failure)) {
                    // A concurrent resource update can make the permission read inconclusive.
                    if (attempt == 0) continue;
                    throw failure;
                }
                // A resource check that finishes after the deadline still takes precedence over expiry.
                invalidate(state, true);
                throw failure instanceof AiErrors.Failure ? failure : AiErrors.error("forbidden");
            }
        }
    }

    private static boolean permissionReadConflict(RuntimeException failure) {
        return failure instanceof DEException error && error.getCategory() == ErrorCategory.CONFLICT
                && "i18n_error_conflict".equals(error.getMessageKey());
    }
    private String scopeKey(AiConversationScene.Context context) {
        return fingerprint(context.resourceId(), context.revision(), context.selectedTables(), context.isCross(), context.editorResource());
    }
    private <T> T authorized(AiAccess.Identity owner, Supplier<T> operation) {
        return new AiIdentityScope(access).call(owner, operation);
    }
    private <T> T authorized(State state, Supplier<T> operation) {
        return access.withAcceptedUsage(state.usage, () -> authorized(state.owner, operation));
    }
    private State owned(String id) {
        return owned(id, null, null, null);
    }
    private State owned(String id, String editor, Long socketActor, String progressExecution) {
        State state = sessions.get(id);
        AiAccess.Identity owner;
        try { owner = identity(); }
        catch (RuntimeException failure) {
            // A trusted logged-in actor may always retire their own stale state, even when current access was revoked.
            if (state != null && RequestContextHolder.getRequestAttributes() != null && V3UserUtil.getLink() == null
                    && Objects.equals(V3UserUtil.getUid(), state.owner.actor())) invalidate(state, true);
            throw failure;
        }
        if (socketActor != null && !Objects.equals(owner.actor(), socketActor)) throw AiErrors.error("forbidden");
        if (state == null) {
            Boolean expired = offlineExpiry.get(id);
            if (editorRoute.restarted(id, owner, editor) || Boolean.TRUE.equals(expired)) throw ended(owner);
            // A retained execution can still confirm invalidation after the local marker was evicted.
            if (progressExecution != null) {
                var engine = runtime.getIfAvailable();
                if (engine != null && engine.wasConversationInvalidated(id, progressExecution))
                    throw AiErrors.error("session_invalidated");
            }
            throw AiErrors.error(expired == null ? "execution_route_unavailable" : "forbidden");
        }
        if (!same(owner, state.owner)) {
            if (Objects.equals(owner.actor(), state.owner.actor())) invalidate(state, true);
            throw AiErrors.error("forbidden");
        }
        if (editor != null && !editor.equals(state.view.editorId())) throw AiErrors.error("forbidden");
        if (state.editor != null && state.expired()) {
            invalidate(state);
            throw ended(owner);
        }
        return state;
    }
    private AiAccess.Identity identity() {
        if (RequestContextHolder.getRequestAttributes() == null) throw AiErrors.error("forbidden");
        return access.capture();
    }
    private boolean same(AiAccess.Identity a, AiAccess.Identity b) { return Objects.equals(a, b); }
    private AiConversationScene scene(String code) {
        var scene = code == null ? null : scenes.get(code); if (scene == null || scene.backgroundOnly()) throw AiErrors.error("unsupported"); return scene;
    }
    private String expiryReason(Run run, long now) {
        if (now >= run.stream.deadline() && run.stream.deadline() <= run.lease) return "timeout";
        if (now >= run.lease) return run.leaseMillis == EDITOR_GRACE_MILLIS ? "connection_interrupted" : "scope_changed";
        return null;
    }
    private void enforceDeadline(Run run, long now) {
        String expired = expiryReason(run, now);
        if (expired == null || !"RUNNING".equals(run.status)) return;
        if ("scope_changed".equals(expired)) {
            invalidate(run.state);
            throw AiErrors.error(expired);
        }
        terminate(run, "FAILED", expired);
    }
    private void expire() {
        long now = System.currentTimeMillis();
        operations.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
        sessions.forEach((id, state) -> {
            synchronized (state) {
                if (state.expired()) { invalidate(state); return; }
                // Idle conversations and retained results are reauthorized on use, not polled in storage.
                Run run = state.active;
                if (run == null) return;
                try {
                    enforceDeadline(run, now);
                    if ("RUNNING".equals(run.status)) authorized(state, () -> { check(state); return null; });
                }
                catch (AiErrors.Failure revoked) { invalidate(state); return; }
                catch (RuntimeException unavailable) { return; }
            }
        });
    }
    @PreDestroy public void destroy() { expiry.shutdownNow(); sessions.values().forEach(this::invalidate); sessions.clear(); operations.clear(); editorOperations.clear(); }
}
