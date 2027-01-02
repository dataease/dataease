package io.dataease.ai.engine.conversation;

import io.dataease.ai.audit.AiDiagnosticRequest;
import io.dataease.ai.audit.AiAuditDrafts;
import io.dataease.ai.audit.AiAuditResources;
import io.dataease.ai.engine.runtime.AiAdmission;
import io.dataease.ai.engine.runtime.AiRuntimeManage;
import io.dataease.ai.engine.runtime.AiToolConversationFeature;
import io.dataease.ai.engine.runtime.AiToolProtocol;
import io.dataease.ai.scene.sql.AiDatasetSqlScene;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.ai.security.identity.AiIdentityScope;
import io.dataease.ai.support.AiErrors;
import io.dataease.ai.support.AiPromptResources;

import io.dataease.api.ai.conversation.AiConversationDtos.*;
import io.dataease.api.ai.conversation.AiSqlGenerateApi;
import io.dataease.api.ai.conversation.AiVisualizationDtos;
import io.dataease.ai.scene.visualization.AiVisualizationReadScene;
import io.dataease.ai.scene.visualization.AiVisualizationScene;
import io.dataease.ai.scene.visualization.IllustrationStudio;
import io.dataease.ai.scene.visualization.ScreenSectionReview;
import io.dataease.ai.scene.visualization.VisualizationRepair;
import io.dataease.ai.scene.visualization.VisualizationOrchestrator;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;
import io.dataease.api.ai.runtime.*;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.permission.util.V3UserUtil;
import io.dataease.utils.CommunityUtils;
import jakarta.annotation.PreDestroy;
import jakarta.persistence.EntityManagerFactory;
import org.springframework.ai.chat.messages.*;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.orm.jpa.EntityManagerHolder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;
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
    private static final int MAX_SESSIONS = 200, MAX_USER_SESSIONS = 4, MAX_TURNS = 50, MAX_RETIRED_RESULTS = 10;
    private record OperationKey(AiAccess.Identity owner, String kind, String key) { }
    private static final class OperationBinding {
        final String fingerprint;
        final AiErrors.Refusal refusal;
        volatile long expiresAt;
        boolean expired(long now) {
            var owner = state;
            return owner != null && owner.editor == null ? owner.expired() : now >= expiresAt;
        }
        volatile boolean ended;
        volatile State state;
        volatile Task task;
        // Cancellation may reach the registry before the original open has resolved its context.
        OperationBinding() { this(null, null); }
        OperationBinding(String fingerprint, AiErrors.Refusal refusal) {
            this.fingerprint = fingerprint;
            this.refusal = refusal;
            expiresAt = System.currentTimeMillis() + SESSION_MILLIS;
        }
        OperationBinding(String fingerprint, State state, Task task) {
            this.fingerprint = fingerprint; this.state = state; this.task = task;
            this.refusal = null;
            expiresAt = state.editor == null ? state.view.expiresAt() : Long.MAX_VALUE;
        }
    }
    private record HistoryTarget(AiConversationScene.Context context, int endExclusive) { }
    // Each turn freezes its own context. The connection belongs to their shared editor activity.
    private final class EditorActivity {
        volatile EditorBinding binding;
        volatile boolean toolHistory;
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
        // A visualization editor retains a few independent, frozen proposals. Only their transport
        // is shared. Authorization, execution limits, offline clocks and proofs remain per activity.
        private final Map<EditorActivity, State> retained = new ConcurrentHashMap<>();

        public EditorBinding(String subscription, BooleanSupplier connected) {
            this.subscription = subscription;
            this.connected = connected;
        }
        private boolean live(State target) {
            return target.editor.binding == this && !target.closed;
        }
        public boolean current() {
            State latest = state;
            return latest == null || live(latest) || retained.values().stream().anyMatch(this::live);
        }
        private boolean sameCanvas(State prior, State next) {
            return "visualization-design".equals(prior.view.scene()) && prior.view.scene().equals(next.view.scene())
                    && prior.owner.equals(next.owner) && prior.view.editorId().equals(next.view.editorId())
                    && Objects.equals(prior.view.resourceId(), next.view.resourceId())
                    && prior.opening.visualization() != null && next.opening.visualization() != null
                    && Objects.equals(prior.opening.visualization().canvasType(), next.opening.visualization().canvasType());
        }
        // The socket serializes bind and close. A reused challenge still requires a fresh, authorized
        // bind for every session. Never let another canvas or a different assistant inherit it.
        private void attach(State next) {
            State prior = state;
            if (prior != null && prior.editor != next.editor) {
                if (!sameCanvas(prior, next) || !current()) throw AiErrors.error("editor_disconnected");
                retained.values().removeIf(target -> !live(target));
                retained.remove(next.editor);
                if (live(prior)) {
                    if (retained.size() >= MAX_TURNS - 1) throw AiErrors.error("session_capacity");
                    retained.put(prior.editor, prior);
                }
            }
            state = next;
        }
        @Override public void close() {
            if (state == null) return;
            state.editor.disconnect(this);
            retained.keySet().forEach(editor -> editor.disconnect(this));
            retained.clear();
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
        // Generic conversations retain the existing idle lifetime. A live attempt has its own
        // queue, execution and disconnect clocks, including when it crosses that idle boundary.
        volatile long keepUntil;
        boolean expired() {
            return editor == null ? System.currentTimeMillis() >= Math.max(view.expiresAt(), keepUntil) : editor.expired();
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
        final Map<String, Task> tasks = new LinkedHashMap<>();
        final Set<OperationKey> operations = new HashSet<>();
        Open opening;
        String datasetRef;
        final AiAccess.AcceptedUsage usage;
        volatile boolean closed;
        boolean endedOffline;
        final Map<String, Run> runs = new LinkedHashMap<>();
        Run active;
        final AtomicBoolean executing = new AtomicBoolean();
        State(Session view, AiAccess.Identity owner, AiConversationScene.Context context, AiConversationScene.Context suggestionOrigin,
              AiAccess.AcceptedUsage usage) {
            this.view = view; this.owner = owner; this.context = context; this.suggestionOrigin = suggestionOrigin;
            this.usage = usage;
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
        final Map<String, Object> turnFacts;
        final List<String> previousReadTables;
        final Map<String, Object> selectedSuggestion;
        final Locale editorLocale;
        long historyVersion;
        final Map<String, Run> retries = new HashMap<>();
        final VisualizationOrchestrator visualization = new VisualizationOrchestrator();
        Run first, latest;
        Task(State state, Turn request, Prompt prompt, AiToolProtocol.Input input, long historyVersion,
             boolean synchronousHistory, Map<String, Object> turnFacts, List<String> previousReadTables) {
            this.turnFacts = turnFacts;
            this.previousReadTables = previousReadTables;
            this.synchronousHistory = synchronousHistory;
            this.selectedSuggestion = selection(state, request);
            this.editorLocale = LocaleContextHolder.getLocale();
            this.state = state; this.request = request; this.prompt = prompt; this.input = input; this.historyVersion = historyVersion;
            priorAnswers = state.stepHistory.size();
            toolConversation = !input.tools().isEmpty() || !state.toolHistory.isEmpty();
        }
    }
    private static final int INLINE_TOOL_RESULT_BYTES = 2048;
    private static final long QUEUE_POLL_MILLIS = 100;
    private static final long RECHECK_MILLIS = 1000;
    private static final long LEASE_MILLIS = 15000;
    private static final long EDITOR_GRACE_MILLIS = 30000;
    private static final class Run {
        final State state;
        final Task task;
        final String attemptId = UUID.randomUUID().toString();
        final String sourceAttemptId;
        final int attemptNumber;
        int answerNumber;
        final Integer retryOf;
        Metering metering;
        boolean replayUnsafe;
        boolean attemptedNativePlacement;
        String question;
        final AiRuntimeManage.StreamHandle stream;
        AiAdmission.Ticket ticket;
        Runnable begin;
        boolean active() { return "RUNNING".equals(status) || "QUEUED".equals(status); }
        List<AiToolProtocol.Message> transcript = new ArrayList<>();
        final Set<String> toolIds = new HashSet<>(), toolRequests = new HashSet<>();
        final Set<String> replayedDialectReads = new HashSet<>();
        AiConversationScene.ToolExecution tools;
        // Only successful calls contribute to the formal recommendation; raw bindings stay server-side.
        final List<Tool> resultTools = new ArrayList<>();
        final Map<Result, String> suggestions = new LinkedHashMap<>();
        Result reusedSuggestion;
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
        AiConversationScene.InvalidAnswer.Alternative alternative = AiConversationScene.InvalidAnswer.Alternative.NONE;
        VisualizationRepair repair;
        long sequence, cursorBeforeTermination;
        final boolean editorConversation;
        final long leaseMillis;
        volatile long lease;
        volatile String status = "RUNNING";
        Run(State state, Task task, AiRuntimeManage.StreamHandle stream, boolean editor) {
            editorConversation = editor;
            leaseMillis = editor ? EDITOR_GRACE_MILLIS : LEASE_MILLIS;
            lease = task.synchronousHistory ? Long.MAX_VALUE : System.currentTimeMillis() + leaseMillis;
            this.state = state; this.task = task; this.question = task.request.text(); this.stream = stream;
            sourceAttemptId = task.latest == null ? null : task.latest.attemptId;
            retryOf = task.latest == null ? null : task.latest.answerNumber;
            attemptNumber = task.latest == null ? 1 : task.latest.attemptNumber + 1;
        }
        boolean oneShot() { return editorConversation && state.editor == null; }
        void checkEventCapacity() {
            if (events.size() >= 20000) throw AiErrors.diagnostic("response_limit", "RESPONSE", null, "event_count");
        }
    }
    private final EditorConversationRoute editorRoute;
    private final Map<String, State> sessions = new ConcurrentHashMap<>();
    // One-shot requests share foreground admission but never occupy editor sessions.
    private final Map<String, State> generations = new ConcurrentHashMap<>();
    private final Queue<Run> waiting = new ConcurrentLinkedQueue<>();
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
    // Refusals must not consume the capacity reserved for opening or running editors.
    private final Map<OperationKey, OperationBinding> refusals = new ConcurrentHashMap<>();

    private OperationBinding lookup(OperationKey key) {
        var binding = operations.get(key);
        if (binding == null) binding = editorOperations.get(key);
        return binding == null ? refusals.get(key) : binding;
    }

    private String fingerprint(Object... values) {
        var input = new StringBuilder();
        for (Object value : values) { String text = value == null ? null : value.toString(); input.append(text == null ? -1 : text.length()).append(':'); if (text != null) input.append(text); }
        return AiPromptFingerprint.of(new Prompt(input.toString()));
    }
    private OperationBinding operation(AiAccess.Identity owner, String kind, String key, String fingerprint) {
        if (key == null) return null;
        var binding = lookup(new OperationKey(owner, kind, key));
        if (binding != null) {
            if (binding.fingerprint != null && !binding.fingerprint.equals(fingerprint)) throw AiErrors.error("conflict");
            if (binding.refusal != null && !binding.expired(System.currentTimeMillis()))
                throw binding.refusal.replay();
            if (binding.state == null || binding.expired(System.currentTimeMillis())) {
                if (binding.ended) throw ended(owner);
                throw AiErrors.error("scope_changed");
            }
        }
        return binding;
    }
    // Reuse the business replay key, not the per-HTTP request ID. Keep only the safe refusal,
    // bounded by the same window as an abandoned opening. A replay never adds an audit row.
    private void reject(AiAccess.Identity owner, String scene, String stage, String kind, String key,
                        String fingerprint, AiErrors.Failure failure) {
        String reason = failure.admissionCode();
        if (reason == null || failure.getErrorData() != null || AiDiagnosticRequest.currentId() == null) return;
        // One-shot generation has no editor operation to replay or serialize.
        if (kind == null) {
            runtime.getObject().reject(owner, scene, stage, reason).attach(failure);
            return;
        }
        synchronized (sessions) {
            if (key != null) {
                if (operation(owner, kind, key, fingerprint) != null) return;
                if (refusals.size() >= MAX_SESSIONS * (MAX_TURNS + 1)) {
                    new AiErrors.Refusal(reason, null).attach(failure);
                    return;
                }
            }
            var refusal = runtime.getObject().reject(owner, scene, stage, reason);
            refusal.attach(failure);
            if (key != null) refusals.put(new OperationKey(owner, kind, key), new OperationBinding(fingerprint, refusal));
        }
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
    @Autowired
    private AiAuditResources auditResources;
    @Autowired
    private EntityManagerFactory entityManagerFactory;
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
        expiry.scheduleWithFixedDelay(this::expire, RECHECK_MILLIS, RECHECK_MILLIS, TimeUnit.MILLISECONDS);
        expiry.scheduleWithFixedDelay(this::promote, QUEUE_POLL_MILLIS, QUEUE_POLL_MILLIS, TimeUnit.MILLISECONDS);
    }
    @Override public boolean supportsStreaming() { return true; }
    @Override public String code() { return "development-assistant"; }
    public List<Resource> resources() {
        var owner = identity();
        return access.withAcceptedUsage(access.acceptUsage(owner), () -> authorized(owner, () -> scene("dataset-sql").resources().stream().map(resource -> new Resource(resource.id(), resource.name())).toList()));
    }
    public Session open(Open request) {
        AiAccess.Identity owner = identity();
        if (request == null || request.editorId() == null || request.editorId().isBlank() || request.editorId().length() > 100)
            throw AiErrors.error("invalid");
        if (request.resourceId() != null && !request.resourceId().matches("[0-9]{1,20}|")) {
            if (!request.resourceId().matches(AiVisualizationDtos.UNSAVED_CANVAS)) throw AiErrors.error("invalid");
            if (!"visualization-design".equals(request.scene())) throw AiErrors.error("forbidden");
        }
        key(request.openKey());
        String opening = fingerprint("open", request.scene(), request.resourceId(), request.editorId(), request.sql());
        if (request.datasetId() != null || request.datasetDraftId() != null) {
            boolean sql = "dataset-sql".equals(request.scene());
            if (request.datasetId() != null && (!sql || request.datasetId() <= 0 || request.datasetDraftId() != null)
                    || !sql && !"dataset-calc-field".equals(request.scene()))
                throw AiErrors.error("invalid");
            opening = fingerprint("dataset", opening, request.datasetId(), request.datasetDraftId());
        }
        if (Boolean.TRUE.equals(request.isCross())) opening = fingerprint("cross", opening);
        if (request.systemVariableNames() != null)
            opening = fingerprint("variables", opening, io.dataease.utils.JsonUtil.toJSONString(request.systemVariableNames()));
        if (request.systemVariableIds() != null)
            opening = fingerprint("variableIds", opening, io.dataease.utils.JsonUtil.toJSONString(request.systemVariableIds()));
        boolean oversizedDraft = false;
        String draftVersion = AiPromptFingerprint.of(new Prompt(Objects.toString(request.sql(), "")));
        if (request.sqlVariableDetails() != null) {
            if (!"dataset-sql".equals(request.scene())) throw AiErrors.error("invalid");
            // An editor with no variables sends []. Keep the SQL-only draft used by task origins.
            if (!request.sqlVariableDetails().matches("\\s*\\[\\s*]\\s*")) {
                draftVersion = fingerprint(draftVersion, request.sqlVariableDetails());
                opening = fingerprint(opening, draftVersion);
            }
        }
        if (request.calcField() != null) {
            if (!"dataset-calc-field".equals(request.scene())) throw AiErrors.error("invalid");
            String draft = (String) io.dataease.utils.JsonUtil.toJSONString(request.calcField());
            if (draft == null) throw AiErrors.error("invalid");
            oversizedDraft = draft.length() > 512_000;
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
            if (!"visualization-read".equals(request.scene()) || request.previousSessionId() != null)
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
        if (Boolean.TRUE.equals(request.lookupOnly())) throw AiErrors.error("editor_disconnected");
        var scene = scene(request.scene());
        try {
            if (request.sql() != null && request.sql().length() > 30000
                    || request.sqlVariableDetails() != null && request.sqlVariableDetails().length() > 131072)
                throw AiErrors.error("request_input_limit");
            if (oversizedDraft) throw AiErrors.error("input_limit");
            return createSession(request, owner, opening, draftVersion, scene);
        } catch (AiErrors.Failure failure) {
            if (scene.editorConversation())
                reject(owner, scene.code(), "OPEN", "open", request.openKey(), opening, failure);
            throw failure;
        }
    }
    private AiConversationScene.Context resolve(Open request, AiAccess.Identity owner, AiAccess.AcceptedUsage usage,
                                                AiConversationScene scene) {
        return access.withAcceptedUsage(usage, () -> authorized(owner, () -> {
            var resolved = scene.resolve(request);
            scene.authorize(resolved);
            if (scene instanceof AiVisualizationScene visualization && request.visualization().dialogue() != null) {
                if (request.previousSessionId() != null) throw AiErrors.error("invalid");
                return visualization.withDialogue(resolved, visualizationTurns(owner, request));
            }
            return resolved;
        }));
    }
    private Session createSession(Open request, AiAccess.Identity owner, String opening,
                                  String draftVersion, AiConversationScene scene) {
        var usage = access.acceptUsage(owner);
        var context = resolve(request, owner, usage, scene);
        State source = null;
        long sourceHistory = 0;
        if (request.previousSessionId() != null) {
            if (request.previousSessionId().isBlank() || request.previousSessionId().length() > 100) throw AiErrors.error("invalid");
            source = owned(request.previousSessionId());
            synchronized (source) {
                check(source);
                if (!source.view.scene().equals(scene.code())
                        || !scene.continues(source.context, context) || !source.view.editorId().equals(request.editorId())) throw AiErrors.error("scope_changed");
                sourceHistory = source.historyVersion;
            }
        }
        var suggestionOrigin = verifySuggestionReference(source, request.suggestionReference());
        String id = scene.editorConversation() ? editorRoute.create(owner, request.editorId()) : UUID.randomUUID().toString();
        var view = new Session(id, UUID.randomUUID().toString(), scene.code(), context.resourceId(), context.resourceName(), request.editorId(),
                scene.editorConversation() ? 0 : source == null ? System.currentTimeMillis() + SESSION_MILLIS : source.view.expiresAt(),
                context.revision(), draftVersion, "dataset-sql".equals(scene.code()) ? context.isCross() : null);
        State created = new State(view, owner, context, suggestionOrigin, usage);
        if (scene.editorConversation()) {
            created.editor = source == null ? new EditorActivity() : source.editor;
            // The formula scene has already authorized its canvas, including for older clients.
            if (request.calcField() != null && request.calcField().dataset().getId() != null)
                created.datasetRef = request.calcField().dataset().getId().toString();
            else if (request.datasetDraftId() != null)
                created.datasetRef = AiAuditDrafts.key(owner, request.datasetDraftId());
            else if (request.datasetId() != null)
                created.datasetRef = authorized(created, () -> auditResources.sqlDataset(owner, request.datasetId()));
        }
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
                        if (source.editor != null) {
                            if (source.context.resourceId().equals(context.resourceId()) && source.context.isCross() == context.isCross())
                                created.selectedSuggestion = source.selectedSuggestion;
                        } else {
                            created.history.addAll(source.history); created.toolHistory.addAll(source.toolHistory);
                            var targets = new ArrayList<>(source.historyTargets);
                            int size = source.toolHistory.isEmpty() ? source.history.size() : source.toolHistory.size();
                            int lastEnd = targets.isEmpty() ? 0 : targets.getLast().endExclusive();
                            if (size > lastEnd) targets.add(new HistoryTarget(source.context, size));
                            created.historyTargets = List.copyOf(targets);
                        }
                    }
                    created.turns = source.turns; created.historyVersion = source.historyVersion;
                }
                // Reject before retiring a previous context. A full registry must not break a live editor.
                requireCapacity(created, true);
                boolean retainEveryTurn = scene.editorConversation();
                var retained = sessions.values().stream().filter(state -> same(state.owner, owner) && canEvict(state)
                        && retainEveryTurn == scene(state.view.scene()).editorConversation()).toList();
                if (retained.size() >= (retainEveryTurn ? MAX_TURNS : MAX_RETIRED_RESULTS))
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
                // A retry keeps its frozen Task input. Subsequent questions share the editor’s ordered answers.
                for (State previous : sessions.values()) {
                    if (!same(previous.owner, owner) || !previous.view.editorId().equals(request.editorId())) continue;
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
                .filter(state -> state.executing.get() || !state.retired
                        && !(opening && state.view.editorId().equals(candidate.view.editorId())))
                .map(State::activity)
                .distinct().count();
        if (occupied >= MAX_USER_SESSIONS)
            throw AiErrors.error(candidate.editor == null ? "concurrency" : "session_capacity");
    }
    private List<AiVisualizationScene.CompletedTurn> visualizationTurns(AiAccess.Identity owner, Open request) {
        var entries = request.visualization().dialogue();
        if (entries.size() > 6 || !Set.of("create", "add", "modify", "layout", "check", "route", "arrange", "illustrate").contains(request.visualization().action()))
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
            if (source == null || !same(owner, source.owner)
                    || !request.scene().equals(source.view.scene()) || !request.editorId().equals(source.view.editorId())
                    || !Objects.equals(request.resourceId(), source.view.resourceId())
                    || !Objects.equals(proof.contextVersion(), source.view.contextVersion())
                    || !Objects.equals(proof.draftVersion(), source.view.draftVersion())) continue;
            synchronized (source) {
                if (source.closed || source.expired()) continue;
                Run run = source.runs.get(proof.executionId());
                if (run == null || run.task.latest != run || !"COMPLETED".equals(run.status) || run.result == null
                        || run.result.visualization() == null || run.result.visualization().guidance() != null
                        || run.result.visualization().contextReads() != null) continue;
                try {
                    check(source);
                    run.stream.verifyDelivery();
                } catch (AiErrors.Failure failure) {
                    if (Set.of("forbidden", "scope_changed", "result_expired", "cancelled").contains(failure.safeCode())) continue;
                    throw failure;
                }
                if (entry.illustrationChoice() != null) {
                    var offer = run.result.visualization().illustrationFor(entry.illustrationBackdrop());
                    if (!run.visualizationApplicationChecked || !"applied".equals(entry.state()) || offer == null
                            || entry.illustrationChoice() < 1 || entry.illustrationChoice() > offer.choices().size())
                        throw AiErrors.error("scope_changed");
                } else if (Boolean.TRUE.equals(entry.illustrationBackdrop())) {
                    throw AiErrors.error("scope_changed");
                }
                var selection = request.visualization().filterChoice();
                if (selection != null && selection.componentId() != null && proof.equals(selection.proof())
                        && !run.visualizationApplicationChecked) throw AiErrors.error("scope_changed");
                answers.add(new AiVisualizationScene.CompletedTurn(source.context, run.task.request.text(),
                        run.result.visualization(), entry, run.visualizationApplicationChecked, run.result.analysis()));
            }
        }
        return answers;
    }

    private boolean canEvict(State state) {
        // Every frozen proposal stays available until its editing activity ends.
        return state.editor == null && state.retired && !state.executing.get();
    }
    private void evictOldest(List<State> candidates) {
        candidates.stream().min(Comparator.comparingLong(state -> state.view.expiresAt())).ifPresent(this::invalidate);
    }
    private void key(String key) { if (key != null && (key.isBlank() || key.length() > 100)) throw AiErrors.error("invalid"); }
    private boolean rejectedFormula(Run run) {
        return run.result != null && run.result.calcField() != null
                && Set.of("INVALID", "PREVIEW_FAILED").contains(run.result.calcField().validation());
    }
    private boolean retryEligible(Run run) {
        return !run.replayUnsafe && (Set.of("FAILED", "CANCELLED").contains(run.status) || rejectedFormula(run));
    }
    private record RetryPrompt(String question, VisualizationRepair repair) { }

    private RetryPrompt retryPrompt(Task task) {
        var source = task.latest;
        if (source == null) return new RetryPrompt(null, null);
        if (!(scene(task.state.view.scene()) instanceof AiVisualizationScene)
                || !(source.stream instanceof AiRuntimeManage.Streaming stream) || imageReview(task.state))
            return new RetryPrompt(retryQuestion(task, null), null);

        // A repair cannot consume the input reserved for the frozen request. Measure the
        // serialized diagnostics too (escaping and a long validator message can matter).
        var messages = task.prompt.getInstructions();
        String original = messages.getLast().getText();
        int limit = stream.inputLimit();
        int available = limit > 0 ? limit - messages.stream().mapToInt(m -> m.getText().length()).sum() : Integer.MAX_VALUE;
        var repair = "response_invalid".equals(source.failureCode)
                ? VisualizationRepair.capture(source.text.toString(), available, source.alternative) : null;
        String retry = retryQuestion(task, repair);
        if (repair != null && retry.length() - original.length() > available) {
            repair = null;
            retry = retryQuestion(task, null);
        }
        // At the limit the original, already accepted request can still be retried.
        if (retry.length() - original.length() > available) return new RetryPrompt(null, null);
        return new RetryPrompt(retry, repair);
    }

    private String retryQuestion(Task task, VisualizationRepair repair) {
        Run source = task.latest;
        if (source == null || !scene(task.state.view.scene()).editorConversation()) return null;
        var previous = JSON.createObjectNode();
        String kind = source.stream.recovery().progress().stepKind();
        previous.put("step", rejectedFormula(source) || "TOOL".equals(kind) ? Objects.toString(source.lastTool, "TOOL") : Objects.toString(kind, "EXECUTION"));
        previous.put("reason", rejectedFormula(source) ? source.result.calcField().reason() : source.failureCode);
        if (source.correction != null) previous.put("validation", source.correction);
        previous.put("proposal", rejectedFormula(source) ? source.result.calcField().expression() : source.proposedContent);
        if (repair != null) repair.describe(previous);
        else if ("response_invalid".equals(source.failureCode) && scene(task.state.view.scene()) instanceof AiVisualizationScene visual)
            previous.put("repair", visual.correctionHint(task.state.context));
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
    private Execution execution(Run run) {
        var state = run.state;
        return new Execution(state.view.sessionId(), run.stream.executionId(), state.view.contextVersion(), run.status, run.stream.deadline(),
                null, run.task.id, run.attemptId, run.attemptNumber, run.sourceAttemptId, retryEligible(run), recoveryProgress(run),
                run.ticket.acceptedAt(), run.ticket.queueDeadline(), runningSince(run), waitingQuestion(run));
    }
    /** Only a still-open, same-owner editing activity may become a background result's origin. */
    private static Long runningSince(Run run) { return run.ticket.startedAt() == 0 ? null : run.ticket.startedAt(); }
    private static String waitingQuestion(Run run) { return "QUEUED".equals(run.status) ? run.task.request.text() : null; }
    public void validateTaskOrigin(io.dataease.api.ai.task.AiTaskDtos.Origin origin,
                                   io.dataease.api.ai.task.AiTaskDtos.Submit input, AiConversationScene.Context context) {
        if (origin == null || origin.sessionId() == null) throw AiErrors.error("scope_changed");
        State state = owned(origin.sessionId());
        synchronized (state) {
            authorized(state, () -> { check(state); return null; });
            var view = state.view;
            if (state.retired || !Objects.equals(view.contextVersion(), origin.contextVersion())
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
            if (state.editor != null) {
                int number = state.stepHistory.record(attemptId, state.context, List.of());
                state.stepHistory.complete(attemptId, List.of(), new EditorDialogue.Exchange(input.text(), result.text(),
                        answerFacts(state, number, "COMPLETED", null, Map.of(), List.of(), result)));
            } else if (state.toolHistory.isEmpty()) {
                state.history.add(new UserMessage(input.text())); state.history.add(new AssistantMessage(answer));
            } else {
                state.toolHistory.add(AiToolProtocol.Message.text("user", input.text()));
                state.toolHistory.add(AiToolProtocol.Message.text("assistant", answer));
            }
            state.turns++; state.historyVersion++; state.deliveredTasks.add(attemptId);
        }
    }
    /** One blank editor turn. Runtime checks can resolve its scope, but editor APIs only see sessions. */
    public AiSqlGenerateApi.Response generateSql(AiSqlGenerateApi.Request request) {
        var owner = identity();
        if (request == null || request.datasourceId() == null || request.datasourceId().isBlank()
                || request.question() == null || request.question().isBlank()) throw AiErrors.error("invalid");
        var scene = scene("dataset-sql");
        State state = null;
        Task task = null;
        try {
            if (request.question().length() > 30000) throw AiErrors.error("request_input_limit");
            var usage = access.acceptUsage(owner);
            var open = new Open(scene.code(), request.datasourceId(), UUID.randomUUID().toString(), "", null,
                    null, false, null, null, null, null, null, null, "[]");
            var context = resolve(open, owner, usage, scene);
            var view = new Session(UUID.randomUUID().toString(), UUID.randomUUID().toString(), scene.code(),
                    context.resourceId(), context.resourceName(), open.editorId(), Long.MAX_VALUE, context.revision(),
                    AiPromptFingerprint.of(new Prompt(open.sql())), false);
            state = new State(view, owner, context, null, usage);
            state.opening = open;
            synchronized (generations) {
                if (expiry.isShutdown()) throw AiErrors.error("cancelled");
                generations.put(view.sessionId(), state);
            }
            synchronized (state) {
                var turn = new Turn(view.contextVersion(), request.question(), null, new GenerationBasis(BasisKind.NONE, null, true));
                task = prepareTask(state, turn, availableTools(state), true);
                launch(state, task, null);
                var result = awaitResult(task.first);
                String execution = task.first.stream.executionId();
                if (!scene.applicable(result) || result.sql() == null || result.sql().isBlank() || !AiDatasetSqlScene.previewed(result))
                    return new AiSqlGenerateApi.Response("NO_SUGGESTION", execution, null, null);
                return new AiSqlGenerateApi.Response("SUCCESS", execution, result.sql(), result.sqlValidation());
            }
        } catch (AiErrors.Failure failure) {
            if (task == null || task.first == null)
                reject(owner, scene.code(), "START", null, null, null, failure);
            else {
                var audit = task.first.stream.recovery().audit();
                String diagnostic = audit == null ? null : audit.diagnosticId();
                if (diagnostic != null) failure.setErrorData(Map.of("diagnosticId", diagnostic));
            }
            throw failure;
        } finally {
            if (state != null) {
                generations.remove(state.view.sessionId(), state);
                invalidate(state);
            }
        }
    }
    public Answer turn(String id, Turn request) {
        State state = owned(id);
        if (scene(state.view.scene()).structuredAnswer()) throw AiErrors.unsupported("conversation_unavailable");
        if (request == null || request.text() == null || request.text().isBlank()
                || !Objects.equals(request.contextVersion(), state.view.contextVersion())) throw AiErrors.error("scope_changed");
        if (request.text().length() > 30000) throw AiErrors.error("request_input_limit");
        Run lookup = null;
        synchronized (sessions) {
            synchronized (state) {
                if (state.retired) throw AiErrors.error("scope_changed");
                requireConnection(state, request.subscription());
                if (state.editor != null && !state.editor.toolHistory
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
            if (state.editor != null && state.editor.toolHistory || !state.toolHistory.isEmpty()) throw AiErrors.unsupported("conversation_unavailable");
            var facts = scene(state.view.scene()).turnFacts(state.context);
            var messages = promptHistory(state, facts.prompt());
            messages.add(new UserMessage(currentQuestion(state, request, List.of())));
            Prompt prompt = new Prompt(messages);
            var scope = new AiDataScope(id, state.view.contextVersion(), AiPromptFingerprint.of(prompt), false, null);
            var engine = runtime.getObject();
            state.keepUntil = Long.MAX_VALUE;
            return engine.conversation(code(), scope, state.datasetRef, execution -> {
                var response = engine.current(execution).call(prompt);
                // 身份和资源权限可能在模型执行时变化；交付和写入历史前再次复核。
                authorized(state, () -> { check(state); return null; });
                if (System.currentTimeMillis() >= execution.deadline()) throw AiErrors.error("execution_timeout");
                String text = response.getResult().getOutput().getText();
                if (text == null || text.isBlank()) throw AiErrors.error("response_invalid");
                if (state.retired) throw AiErrors.error("scope_changed");
                state.turns++; state.historyVersion++;
                if (state.editor != null) {
                    state.selectedSuggestion = selection(state, request);
                    int number = state.stepHistory.record(execution.executionId(), state.context, List.of());
                    state.stepHistory.complete(execution.executionId(), List.of(), new EditorDialogue.Exchange(request.text(), text,
                            answerFacts(state, number, "COMPLETED", request, facts.history(), List.of(), null)));
                } else {
                    state.history.add(new UserMessage(request.text())); state.history.add(new AssistantMessage(text));
                }
                return new Answer(id, execution.executionId(), state.view.contextVersion(), "COMPLETED", text);
            });
        } finally { state.keepUntil = 0; state.executing.set(false); }
    }
    private Answer awaitSynchronousAnswer(Run run) {
        Result result = awaitResult(run);
        var view = run.state.view;
        return new Answer(view.sessionId(), run.stream.executionId(), view.contextVersion(), run.status, result.text());
    }
    private Result awaitResult(Run run) {
        State state = run.state;
        synchronized (state) {
            try {
                // A one-shot state may be locked during audit writes. Keep it off the editor scheduler.
                long recheckAt = run.oneShot() ? System.currentTimeMillis() + RECHECK_MILLIS : Long.MAX_VALUE;
                while (run.active()) {
                    if (run.oneShot() && Thread.interrupted()) throw new InterruptedException();
                    long now = System.currentTimeMillis();
                    if (now >= recheckAt) {
                        clearGenerationRequestCache();
                        recheck(run, now);
                        recheckAt = System.currentTimeMillis() + RECHECK_MILLIS;
                        continue;
                    }
                    boolean poll = run.oneShot() && "QUEUED".equals(run.status);
                    if (poll) {
                        pollQueued(run);
                        if (!"QUEUED".equals(run.status)) continue;
                    }
                    long remaining = Math.min(run.stream.deadline(), recheckAt) - System.currentTimeMillis();
                    if (remaining <= 0) enforceDeadline(run, System.currentTimeMillis());
                    else state.wait(poll ? Math.min(remaining, QUEUE_POLL_MILLIS) : remaining);
                }
                if (!run.oneShot()) authorized(state, () -> { check(state); return null; });
                if (!"COMPLETED".equals(run.status)) throw AiErrors.error(run.failureCode);
                if (run.oneShot()) {
                    clearGenerationRequestCache();
                    authorized(state, () -> { run.stream.verifyDelivery(); return null; });
                }
                return run.result;
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                terminate(run, "CANCELLED", "cancelled");
                throw AiErrors.error("cancelled");
            } finally {
                state.runs.remove(run.stream.executionId());
            }
        }
    }

    // Open EntityManager in View keeps entities loaded at admission across the HTTP wait.
    // Only clear the existing request context, never a transaction or a new persistence context.
    private void clearGenerationRequestCache() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) return;
        if (TransactionSynchronizationManager.getResource(entityManagerFactory) instanceof EntityManagerHolder holder
                && !holder.getEntityManager().isJoinedToTransaction()) holder.getEntityManager().clear();
    }

    private Task prepareTask(State state, Turn request, List<AiToolProtocol.Definition> definitions, boolean synchronousHistory) {
        var business = scene(state.view.scene());
        var facts = business.turnFacts(state.context);
        var messages = promptHistory(state, facts.prompt());
        // A bare option number refers to the preceding answer. Its business meaning belongs to the model.
        var previousReadTables = "dataset-sql".equals(state.view.scene())
                && (request.choice() != null || request.text().strip().matches("[1-9１-９][0-9０-９]*"))
                ? state.stepHistory.previousReadTables(state.context) : List.<String>of();
        String question = authorized(state, () -> business.question(state.context, currentQuestion(state, request, previousReadTables)));
        messages.add(new UserMessage(question));
        Prompt prompt;
        if (business.structuredAnswer()) {
            var options = new OpenAiChatOptions();
            options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
            prompt = new Prompt(List.copyOf(messages), options);
        } else prompt = new Prompt(List.copyOf(messages));
        return new Task(state, request, prompt,
                toolInput(state, messages.getFirst().getText(), question, definitions), state.historyVersion,
                synchronousHistory, facts.history(), previousReadTables);
    }
    private String turnFingerprint(String id, Turn request) {
        String value = fingerprint("chat", id, request.contextVersion(), request.text());
        if (request.generationBasis() != null) value = fingerprint(value, request.generationBasis());
        return request.choice() == null ? value : fingerprint(value, request.choice());
    }
    public Execution start(String id, Turn request) {
        State state = owned(id, request == null ? null : new RefusalLookup("task", request.submissionKey(),
                () -> turnFingerprint(id, request)));
        if (request == null || request.text() == null || request.text().isBlank()
                || !Objects.equals(request.contextVersion(), state.view.contextVersion())) throw AiErrors.error("scope_changed");
        key(request.submissionKey());
        synchronized (sessions) {
        synchronized (state) {
            String accepted = turnFingerprint(id, request);
            var prior = operation(state.owner, "task", request.submissionKey(), accepted);
            Task task = null;
            try {
                authorized(state, () -> { check(state); return null; });
                if (prior != null) {
                    if (prior.state != state || prior.task == null) throw AiErrors.error("conflict");
                    return recordedReplay(prior.task.first);
                }
                if (state.retired) throw AiErrors.unsupported("conversation_unavailable");
                requireConnection(state, request.subscription());
                if (request.text().length() > 30000) throw AiErrors.error("request_input_limit");
                if (state.turns >= MAX_TURNS || state.tasks.size() >= MAX_TURNS)
                    throw AiErrors.error(state.editor == null ? "input_limit" : "conversation_turn_limit");
                task = prepareTask(state, request, availableTools(state), false);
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
            } catch (AiErrors.Failure failure) {
                if (state.editor != null && request.subscription() != null && prior == null && (task == null || task.first == null))
                    reject(state.owner, state.view.scene(), "START", "task", request.submissionKey(), accepted, failure);
                throw failure;
            }
        }
        }
    }
    public Execution retry(String id, String executionId, Retry request) {
        // Invalidation clears the task ID. The source execution remains part of the original request.
        var lookup = request == null ? null : new RefusalLookup("invalidated-retry:" + executionId, request.retryKey(),
                () -> fingerprint(id, executionId, request.expectedAttemptId()));
        State state = owned(id, lookup);
        synchronized (sessions) {
        synchronized (state) {
            if (request == null || request.retryKey() == null || request.expectedAttemptId() == null) throw AiErrors.error("invalid");
            key(request.retryKey());
            if (state.closed && !state.endedOffline) replayRefusal(state.owner, lookup);
            Run source = run(state, executionId); Task task = source.task;
            String kind = "retry:" + task.id;
            String fingerprint = lookup.fingerprint().get();
            operation(state.owner, kind, request.retryKey(), fingerprint);
            try {
                authorized(state, () -> { check(state); return null; });
                Run replay = task.retries.get(request.retryKey());
                if (replay != null) {
                    if (!Objects.equals(replay.sourceAttemptId, request.expectedAttemptId())) throw AiErrors.error("conflict");
                    return recordedReplay(replay);
                }
                requireConnection(state, request.subscription());
                if (!Objects.equals(source.attemptId, request.expectedAttemptId()) || task.latest != source) throw AiErrors.error("conflict");
                if (!retryEligible(source)) throw AiErrors.unsupported("retry_unavailable");
                scene(state.view.scene()).authorizeRetry(state.context);
                return launch(state, task, request.retryKey());
            } catch (AiErrors.Failure failure) {
                if (state.editor != null && request.subscription() != null && !task.retries.containsKey(request.retryKey()))
                    reject(state.owner, state.view.scene(), "RETRY", state.closed ? lookup.kind() : kind, request.retryKey(), fingerprint, failure);
                throw failure;
            }
        }
        }
    }
    private Execution recordedReplay(Run run) {
        enforceDeadline(run, System.currentTimeMillis());
        runtime.getObject().recordExecutionRequest(run.stream.executionId());
        return execution(run);
    }
    /** Caller holds state. Editor operations also hold sessions to protect their activity slot. */
    private Execution launch(State state, Task task, String retryKey) {
        if (state.retired) requireCapacity(state, false);
        if (state.runs.size() >= MAX_TURNS || state.stepHistory.size() >= MAX_TURNS)
            throw AiErrors.error(state.editor == null ? "input_limit" : "conversation_turn_limit");
        if (!state.executing.compareAndSet(false, true)) throw AiErrors.error("concurrency");
        try {
            authorized(state, () -> { check(state); return null; });
            String id = state.view.sessionId();
            var attempt = retryPrompt(task);
            String retry = attempt.question();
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
                if (task.latest != null && task.latest.stream instanceof AiRuntimeManage.Streaming previous)
                    prompt = task.visualization.content(prompt, previous.inputLimit());
                var scope = new AiDataScope(id, state.view.contextVersion(), AiPromptFingerprint.of(prompt), false, null);
                stream = runtime.getObject().stream(code(), scope, prompt);
            }
            var scene = scene(state.view.scene());
            var run = new Run(state, task, stream, scene.editorConversation());
            run.repair = attempt.repair();
            run.ticket = stream.admitForeground();
            state.keepUntil = Long.MAX_VALUE;
            run.status = run.ticket.startedAt() == 0 ? "QUEUED" : "RUNNING";
            if ("QUEUED".equals(run.status)) run.events.add(new Event(++run.sequence, "QUEUED", null, null));
            stream.recovery().link(new AiExecutionLink(task.id, run.attemptId, run.attemptNumber, run.sourceAttemptId));
            if (stream instanceof AiRuntimeManage.ToolStreaming) run.transcript.addAll(input.messages());
            for (Run old : state.runs.values()) discardText(old, scene(state.view.scene()).editorConversation());
            if (scene(state.view.scene()).editorConversation())
                run.answerNumber = state.stepHistory.record(stream.executionId(), state.context, List.of());
            state.runs.put(stream.executionId(), run); state.active = run;
            task.latest = run; if (task.first == null) task.first = run;
            if (retryKey != null) task.retries.put(retryKey, run);
            var capture = stream.recovery().audit();
            if (capture != null) {
                if (run.editorConversation) capture.bindConversation(state.view.sessionId(), state.datasetRef);
                capture.acceptForeground(run.ticket);
            }
            var acceptedInput = input;
            run.begin = () -> {
                // A shortcut echoes the assistant's option label, including any unverified table names.
                String authorText = task.request.choice() == null ? task.request.text() : "";
                run.tools = scene.beginTurn(state.context, authorText, task.previousReadTables);
                if (scene instanceof AiVisualizationScene && state.opening != null) {
                    stream.recovery().usage().stage(VisualizationOrchestrator.stage(
                            state.opening.visualization(), run.repair != null));
                } else if (scene instanceof AiVisualizationReadScene reading)
                    stream.recovery().usage().stage(reading.plansAnalysis(state.context) ? "selectCharts" : "interpret");
                if (scene instanceof AiVisualizationScene visual && visual.hasSelectedDraft(state.context))
                    complete(run, AnswerSource.DRAFT_SELECTION, "Confirmed authoring selection.");
                else if (stream instanceof AiRuntimeManage.ToolStreaming tools) tools.send(acceptedInput, () -> progress(run), text -> append(run, text), step -> toolStep(run, step), failure -> fail(run, failure));
                else if (scene instanceof AiVisualizationScene && imageReview(state)) {
                    ((AiRuntimeManage.Streaming) stream).startReview(state.context.resourceId(), state.opening.visualization(),
                            () -> progress(run), text -> append(run, text), () -> complete(run), failure -> fail(run, failure));
                }
                else if (scene instanceof AiVisualizationScene visual)
                    startVisualization(run, (AiRuntimeManage.Streaming) stream, visual);
                else ((AiRuntimeManage.Streaming) stream).start(() -> progress(run), text -> append(run, text), () -> complete(run), failure -> fail(run, failure));
            };
            try {
                if ("RUNNING".equals(run.status)) begin(run);
                // Concurrent one-shot audit writes can finish out of admission order. Each caller polls its own ticket.
                else if (!run.oneShot()) waiting.add(run);
            } catch (RuntimeException failure) {
                fail(run, failure);
                // Preserve immediate validation errors for synchronous callers.
                if (!run.oneShot() && (state.editor == null || task.synchronousHistory || state.closed || !"FAILED".equals(run.status)))
                    throw failure;
            }
            return execution(run);
        } catch (RuntimeException failure) { state.executing.set(false); throw failure; }
    }
    // Called under the same state lock as completion. Publish only the stage, never a partial
    // model answer, dataset metadata or unverified chart bindings.
    private void visualizationStage(Run run, String stage) {
        run.stream.recovery().usage().stage(stage.substring("VISUALIZATION_".length()).toLowerCase(Locale.ROOT));
        run.checkEventCapacity();
        run.events.add(new Event(++run.sequence, stage, null, null));
    }

    private void startVisualization(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene) {
        var probe = run.task.first == run
                ? scene.exploration(run.state.context, run.task.request.text()) : null;
        var budget = visualizationBudget(stream);
        if (!budget.canExplore(probe)) {
            stream.startPlan(run.state.opening.visualization(), () -> progress(run), text -> append(run, text),
                    () -> complete(run), failure -> fail(run, failure));
            return;
        }
        visualizationStage(run, "VISUALIZATION_ANALYSIS_PLAN");
        var buffer = new StringBuilder();
        stream.explore(analysisPrompt(probe), budget.explorationDeadline(),
                () -> progress(run), delta -> {
                    if (buffer.length() + delta.length() > 8192) throw AiErrors.error("response_invalid");
                    buffer.append(delta);
                }, () -> resumeVisualization(run, stream, scene, buffer.toString()), failure -> {
                    if (optionalAnalysisFailure(failure))
                        resumeVisualization(run, stream, scene, null);
                    else fail(run, failure);
                });
    }

    // Only the short exploration deadline may expire independently. progress() also checks the outer
    // deadline, cancellation, lease and permissions before any further work can be dispatched.
    static boolean optionalAnalysisFailure(Throwable failure) {
        return VisualizationOrchestrator.optionalAnalysisFailure(failure);
    }

    private static VisualizationOrchestrator.Budget visualizationBudget(AiRuntimeManage.Streaming stream) {
        var usage = stream.recovery().usage();
        return new VisualizationOrchestrator.Budget(stream.deadline(),
                usage.maxModelRequests() - usage.modelRequests(), stream.inputLimit());
    }

    private AiVisualizationScene.Analysis readVisualizationAnalysis(Run run, AiRuntimeManage.Streaming stream,
                                                                     AiVisualizationScene scene, String proposal) {
        synchronized (run.state) { progress(run); }
        // No native queries under the conversation monitor. Stop, lease renewal and authorization stay responsive.
        return withEditorContext(run, () -> {
            stream.verifyDelivery();
            return scene.analyze(run.state.context, run.task.request.text(), proposal, stream.deadline(),
                    () -> progress(run), explorationProgress(run));
        });
    }

    private AiVisualizationScene.ExplorationProgress explorationProgress(Run run) {
        return new AiVisualizationScene.ExplorationProgress() {
            @Override public void profile() { stage("VISUALIZATION_PROFILING"); }
            @Override public void drill() { stage("VISUALIZATION_CONTRIBUTION"); }
            @Override public void replan() { stage("VISUALIZATION_REPLAN"); }
            @Override public void confirm() { stage("VISUALIZATION_CONFIRM_INDICATORS"); }
            private void stage(String stage) {
                synchronized (run.state) {
                    progress(run);
                    visualizationStage(run, stage);
                }
            }
        };
    }

    private static Prompt analysisPrompt(AiVisualizationScene.Exploration probe) {
        return visualizationPrompt(probe.instruction(), probe.input());
    }

    private static Prompt visualizationPrompt(String instruction, String input) {
        var options = new OpenAiChatOptions();
        options.setResponseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build());
        var system = new SystemMessage(VisualizationOrchestrator.jsonInstruction(instruction));
        return new Prompt(List.of(system, new UserMessage(input)), options);
    }

    private void resumeVisualization(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene, String proposal) {
        try {
            String question = run.task.request.text();
            // Resolve ambiguous scope before querying. The original and the
            // reviewed proposal always take exactly one authorized read path.
            var scope = scene.analysisReview(run.state.context, question, proposal);
            if (scope != null && requestVisualizationProbe(run, stream, scope.probe(), "VISUALIZATION_REPLAN",
                    reply -> finishAnalysisReview(run, stream, scene, proposal, scope, reply))) return;
            var analysis = readVisualizationAnalysis(run, stream, scene, proposal);
            var ratio = analysis == null ? null : analysis.ratioReview(run.state.opening.visualization(), question);
            if (ratio != null && requestVisualizationProbe(run, stream, ratio.probe(), "VISUALIZATION_CONFIRM_INDICATORS",
                    reply -> finishRatioReview(run, stream, analysis, ratio, reply))) return;
            if (analysis != null && requestVisualizationProbe(run, stream, analysis.groupRequest(question),
                    "VISUALIZATION_METRIC_GROUPS", reply -> startVisualizationContent(run, stream, analysis, reply))) return;
            startVisualizationContent(run, stream, analysis, null);
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    private void finishRatioReview(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene.Analysis analysis,
                                   AiVisualizationScene.AnalysisReview review, String reply) {
        try {
            String handoff = reply == null ? null : review.apply(reply);
            if (handoff == null) {
                startVisualizationContent(run, stream, analysis, null);
                return;
            }
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                progress(run);
                authorized(run.state, () -> { stream.verifyDelivery(); return null; });
                run.task.visualization.observed(analysis);
                run.text = new StringBuilder(handoff);
            }
            complete(run);
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    // Scope, ratio and metric pairing share one optional model call.
    private boolean requestVisualizationProbe(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene.Exploration probe,
                                               String stage, java.util.function.Consumer<String> completed) {
        return requestVisualizationProbe(run, stream, probe, stage, completed, false);
    }

    private boolean requestVisualizationProbe(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene.Exploration probe,
                                               String stage, java.util.function.Consumer<String> completed, boolean scopeReview) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return false;
            var budget = visualizationBudget(stream);
            if (!budget.canExplore(probe)) return false;
            progress(run);
            authorized(run.state, () -> { stream.verifyDelivery(); return null; });
            visualizationStage(run, stage);
            var buffer = new StringBuilder();
            stream.groupMeasures(analysisPrompt(probe), budget.explorationDeadline(), scopeReview, () -> progress(run), delta -> {
                if (buffer.length() + delta.length() > 4096) throw AiErrors.error("response_invalid");
                buffer.append(delta);
            }, () -> completed.accept(buffer.toString()), failure -> {
                if (optionalAnalysisFailure(failure)) completed.accept(null);
                else fail(run, failure);
            });
            return true;
        }
    }

    private void finishAnalysisReview(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                      String proposal, AiVisualizationScene.AnalysisReview scope, String reply) {
        try {
            String corrected = reply == null ? null : scope.apply(reply);
            var analysis = readVisualizationAnalysis(run, stream, scene, corrected == null ? proposal : corrected);
            startVisualizationContent(run, stream, analysis, null);
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    private void startVisualizationContent(Run run, AiRuntimeManage.Streaming stream,
                                           AiVisualizationScene.Analysis analysis, String groups) {
        try {
            var question = run.task.request.text();
            if (groups != null && !groups.isBlank()) {
                try {
                    analysis = analysis.withGroups(groups, question);
                } catch (AiErrors.Failure invalid) {
                    if (!optionalAnalysisFailure(invalid)) throw invalid;
                }
            }
            var grouped = analysis;
            if (grouped != null && requestVisualizationProbe(run, stream, grouped.reportScopeRequest(question),
                    "VISUALIZATION_CONFIRM_INDICATORS",
                    reply -> resumeVisualizationContent(run, stream, grouped, reply), true)) return;
            resumeVisualizationContent(run, stream, grouped, null);
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    private void resumeVisualizationContent(Run run, AiRuntimeManage.Streaming stream,
                                            AiVisualizationScene.Analysis analysis, String scope) {
        try {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                progress(run);
                authorized(run.state, () -> { stream.verifyDelivery(); return null; });
                if (analysis != null && scope != null) {
                    try {
                        analysis = analysis.withReportScopeReview(scope);
                    } catch (AiErrors.Failure invalid) {
                        if (!optionalAnalysisFailure(invalid)) throw invalid;
                    }
                }
                run.task.visualization.observed(analysis);
                visualizationStage(run, "VISUALIZATION_CONTENT");
                var content = run.task.visualization.content(run.task.prompt, stream.inputLimit());
                stream.resumePlan(content, () -> progress(run), text -> append(run, text), () -> complete(run),
                        failure -> recoverContent(run, stream, content, failure));
            }
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    private void recoverContent(Run run, AiRuntimeManage.Streaming stream, Prompt content, Throwable failure) {
        try {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                var retry = run.text.isEmpty()
                        ? run.task.visualization.compactContent(content, failure, visualizationBudget(stream)) : null;
                if (retry == null) {
                    fail(run, failure);
                    return;
                }
                progress(run);
                authorized(run.state, () -> { stream.verifyDelivery(); return null; });
                visualizationStage(run, "VISUALIZATION_COMPACT_CONTENT");
                boolean wholeReply = failure instanceof AiErrors.Failure known && "response_limit".equals(known.safeCode());
                stream.retryPlan(retry, wholeReply, () -> progress(run), text -> append(run, text), () -> complete(run),
                        stopped -> fail(run, stopped));
            }
        } catch (RuntimeException stopped) {
            fail(run, stopped);
        }
    }

    private void recoverVisualizationAnalysis(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene) {
        AiVisualizationScene.AnalysisSupplement supplement;
        synchronized (run.state) {
            if (run.repair != null || !run.task.visualization.takeSupplement()) return;
            progress(run);
            supplement = AiVisualizationScene.takeSupplement(run.text.toString());
            if (supplement == null) return;
            run.text = new StringBuilder(supplement.page());
            if (supplement.proposal() == null) return;
        }
        var analysis = readVisualizationAnalysis(run, stream, scene, supplement.proposal());
        synchronized (run.state) {
            progress(run);
            run.task.visualization.supplemented(analysis);
        }
    }

    private void delegateReview(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                VisualizationOrchestrator.Review step, String content, Result original, boolean correctFormat) {
        var review = step.audit();
        var budget = visualizationBudget(stream);
        visualizationStage(run, step.intent() ? "VISUALIZATION_INTENT_REVIEW" : "VISUALIZATION_DATA_REVIEW");
        var prompt = visualizationPrompt(review.instruction(correctFormat), review.input());
        var buffer = new StringBuilder();
        long deadline = step.intent() ? budget.explorationDeadline() : budget.specialistDeadline();
        stream.reviewData(prompt, deadline, correctFormat, () -> progress(run), delta -> {
            if (buffer.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
            buffer.append(delta);
        }, () -> {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                try {
                    authorized(run.state, () -> { run.stream.verifyDelivery(); return null; });
                    progress(run);
                    Result reviewed;
                    try {
                        reviewed = review.merge().apply(buffer.toString());
                    } catch (AiVisualizationScene.InvalidReviewFormat invalid) {
                        if (correctFormat || step.intent()) throw invalid.rejection();
                        delegateReview(run, stream, scene, step, content, original, true);
                        return;
                    }
                    if (!advanceVisualization(run, stream, scene, content, reviewed, true))
                        complete(run, AnswerSource.MODEL_TEXT, null, reviewed);
                } catch (RuntimeException failure) {
                    fail(run, failure);
                }
            }
        }, failure -> {
            if (step.intent() && optionalAnalysisFailure(failure)) {
                // The original route was already validated. A failed optional review
                // cannot change its scope. Completion rechecks cancellation and access.
                complete(run, AnswerSource.MODEL_TEXT, null, original);
            } else fail(run, failure);
        });
    }

    private boolean advanceVisualization(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                         String content, Result result, boolean reviewed) {
        var step = withEditorContext(run, () -> run.task.visualization.next(scene, run.state.context,
                run.task.request.text(), content, result, reviewed));
        if (step instanceof VisualizationOrchestrator.Review review) {
            if (review.intent() && !visualizationBudget(stream).canReviewIntent(review.audit())) return false;
            delegateReview(run, stream, scene, review, content, result, false);
        } else if (step instanceof VisualizationOrchestrator.Layout layout)
            delegateLayout(run, stream, layout.design());
        else return false;
        return true;
    }

    // Both preparing the design directory and resolving an image from the design response
    // use the editor's material permissions and translated names, including on a worker.
    private <T> T withEditorContext(Run run, Supplier<T> operation) {
        return authorized(run.state, () -> {
            var previous = LocaleContextHolder.getLocaleContext();
            try {
                LocaleContextHolder.setLocale(run.task.editorLocale);
                return operation.get();
            } finally {
                LocaleContextHolder.setLocaleContext(previous);
            }
        });
    }

    private void delegateLayout(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene.CreationLayout layout) {
        if (layout.compiled() != null) {
            visualizationStage(run, "VISUALIZATION_VERIFIED_LAYOUT");
            finishDesign(run, layout, layout.compiled());
            return;
        }
        visualizationStage(run, "VISUALIZATION_LAYOUT");
        var prompt = visualizationPrompt(layout.instruction(), layout.input());
        var buffer = new StringBuilder();
        Runnable accept = () -> {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                try {
                    Result arranged = withEditorContext(run, () -> layout.merge().apply(buffer.toString()));
                    finishDesign(run, layout, arranged);
                } catch (AiConversationScene.InvalidAnswer invalid) {
                    finishLayoutFailure(run, layout, invalid, buffer.toString());
                }
            }
        };
        try {
            // Leave time to deliver the already validated content if the optional layout stage times out.
            stream.delegate(prompt, visualizationBudget(stream).specialistDeadline(), () -> progress(run), delta -> {
                if (buffer.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
                buffer.append(delta);
            }, accept, failure -> finishLayoutFailure(run, layout, failure, null));
        } catch (RuntimeException failure) {
            finishLayoutFailure(run, layout, failure, null);
        }
    }

    private void finishDesign(Run run, AiVisualizationScene.CreationLayout layout, Result arranged) {
        var studio = layout.studio();
        if (studio == null || !studio.needed()) {
            complete(run, AnswerSource.MODEL_TEXT, null, arranged);
            return;
        }
        draw(run, studio, null, () -> {
            var illustrated = withEditorContext(run, () -> {
                run.stream.verifyDelivery();
                return studio.finish(arranged);
            });
            complete(run, AnswerSource.MODEL_TEXT, null, illustrated);
        });
    }

    private void draw(Run run, IllustrationStudio studio, String correction, Runnable deliver) {
        if (!(run.stream instanceof AiRuntimeManage.Streaming stream)) throw AiErrors.error("cancelled");
        var budget = visualizationBudget(stream);
        var brief = studio.input(correction);
        var instruction = studio.instruction(correction);
        if (budget.remainingRequests() < 1 || budget.specialistDeadline() <= System.currentTimeMillis() + 3000
                || !budget.fitsPrompt(instruction, brief)) {
            finishDrawing(run, studio, deliver, null, false);
            return;
        }
        visualizationStage(run, correction != null ? "VISUALIZATION_REDRAW"
                : studio.reviewing() ? "VISUALIZATION_ART_REVIEW" : "VISUALIZATION_ARTWORK");
        var prompt = visualizationPrompt(instruction, brief);
        var buffer = new StringBuilder();
        java.util.function.Consumer<Throwable> failed = failure -> {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                String code = failure instanceof AiErrors.Failure known ? known.safeCode() : null;
                switch (studio.recovery(code, correction != null)) {
                    case REDRAW -> draw(run, studio, "上一稿过长或未形成有效 JSON。只保留主体和少量细节，返回简短、完整的分层画稿。", deliver);
                    case DELIVER -> finishDrawing(run, studio, deliver, null, false);
                    case FAIL -> fail(run, failure);
                }
            }
        };
        try {
            stream.illustrate(prompt, budget.specialistDeadline(), () -> progress(run), delta -> {
                if (buffer.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
                buffer.append(delta);
            }, () -> finishDrawing(run, studio, deliver, buffer.toString(), correction == null), failed);
        } catch (RuntimeException failure) {
            failed.accept(failure);
        }
    }

    private void finishDrawing(Run run, IllustrationStudio studio, Runnable deliver,
                               String drawing, boolean correctable) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            try {
                progress(run);
                if (drawing != null) {
                    try {
                        studio.accept(drawing);
                    } catch (AiConversationScene.InvalidAnswer invalid) {
                        // An invalid critique (e.g. duplicate JSON keys) gets
                        // the same single, budgeted correction as a first sketch.
                        // The last validated drawing remains available throughout.
                        if (correctable) {
                            draw(run, studio, invalid.getMessage(), deliver);
                            return;
                        }
                        // An invalid review cannot overwrite a verified drawing.
                        studio.next();
                    }
                    if (studio.needed()) {
                        draw(run, studio, null, deliver);
                        return;
                    }
                }
                deliver.run();
            } catch (RuntimeException failure) {
                fail(run, failure);
            }
        }
    }

    private void finishLayoutFailure(Run run, AiVisualizationScene.CreationLayout layout, Throwable failure, String completeReply) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            String code = failure instanceof AiConversationScene.InvalidAnswer ? "response_invalid"
                    : failure instanceof AiErrors.Failure known ? known.safeCode() : null;
            if (!VisualizationOrchestrator.canUseNativeLayout(code)) {
                fail(run, failure);
                return;
            }
            try {
                progress(run);
                authorized(run.state, () -> { run.stream.verifyDelivery(); return null; });
                var fallback = withEditorContext(run, () -> layout.fallback().apply(completeReply));
                var recovery = run.stream.recovery();
                recovery.execute("TOOL", run.stream.deadline(), () -> progress(run), () -> true, () ->
                        recovery.tool(UUID.randomUUID().toString(), "use_default_creation_layout", Map.of("reason", code),
                                () -> AiToolProtocol.result(Map.of("status", "FALLBACK", "layout", fallback.mode()))));
                visualizationStage(run, "VISUALIZATION_DEFAULT_LAYOUT");
                finishDesign(run, layout, fallback.result());
            } catch (RuntimeException denied) {
                fail(run, denied);
            }
        }
    }

    // Check only the local head on short waits. The global coordinator decides order across nodes
    // and direct SDK callers.
    private void promote() {
        for (Run run; (run = waiting.peek()) != null; ) {
            synchronized (run.state) {
                if (!"QUEUED".equals(run.status)) { waiting.remove(run); continue; }
                pollQueued(run);
                if ("QUEUED".equals(run.status)) return;
            }
        }
    }
    private void pollQueued(Run run) {
        try {
            enforceDeadline(run, System.currentTimeMillis());
            if (run.active() && run.ticket.tryStart()) begin(run);
        } catch (RuntimeException failure) { fail(run, failure); }
    }
    private void begin(Run run) {
        var work = run.begin;
        run.begin = null;
        if ("QUEUED".equals(run.status)) {
            waiting.remove(run);
            run.status = "RUNNING";
            run.events.add(new Event(++run.sequence, "RUNNING", null, null));
            var capture = run.stream.recovery().audit();
            if (capture != null) capture.startForeground(run.ticket);
            if (run.task.synchronousHistory) run.state.notifyAll();
            if (run.oneShot()) clearGenerationRequestCache();
            authorized(run.state, () -> { check(run.state); work.run(); return null; });
        } else work.run();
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
                if (binding.order < state.editor.lastConnection) throw AiErrors.error("editor_disconnected");
                binding.attach(state);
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
                        if (!heartbeat && cursor == run.sequence && run.active()) return null;
                        if (!authenticated.getAsBoolean()) throw AiErrors.error("forbidden");
                        return events(state, execution, cursor, run.leaseMillis != EDITOR_GRACE_MILLIS);
                    }
                }
                @Override public void renewLease() {
                    synchronized (state) {
                        long now = System.currentTimeMillis();
                        if (run.leaseMillis == EDITOR_GRACE_MILLIS && now < run.lease && run.active())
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
                    if ((run.active() || "COMPLETED".equals(run.status))) run.stream.verifyDelivery();
                    else check(state);
                    return null;
                });
            } catch (RuntimeException failure) {
                if (permissionReadConflict(failure)) throw failure;
                if (failure instanceof AiErrors.Failure known && Set.of("conflict", "disabled", "organization_disabled", "model_unavailable", "configuration_unavailable").contains(known.safeCode())) {
                    if (!run.active()) throw failure;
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
                if ((run.active() || "COMPLETED".equals(run.status))) run.stream.verifyDelivery();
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
            enforceDeadline(run, System.currentTimeMillis());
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
        var audit = run.stream.recovery().audit();
        return new Events(session.sessionId(), run.stream.executionId(), session.contextVersion(), run.status, run.sequence,
                run.events.stream().filter(event -> event.sequence() > after).toList(), run.result, run.task.id, run.attemptId, run.attemptNumber,
                run.sourceAttemptId, retryEligible(run), recoveryProgress(run), run.metering,
                run.suggestions.entrySet().stream()
                        .map(entry -> visibleSuggestion(entry.getKey(), entry.getValue())).toList(),
                run.ticket.acceptedAt(), run.ticket.queueDeadline(), runningSince(run), run.ticket.deadline(), waitingQuestion(run),
                run.state.editor == null || run.active() || audit == null ? null : audit.diagnosticId());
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
    private boolean imageReview(State state) {
        var open = state.opening == null ? null : state.opening.visualization();
        if (open != null && "guide".equals(open.action()) && "reference".equals(open.purpose())) return true;
        var layout = open == null ? null : open.checkLayout();
        return layout != null && layout.render() != null && layout.render().previewId() != null;
    }

    public AiVisualizationDtos.ReviewAccess prepareVisualizationReview(String id, String execution,
                                                                        AiVisualizationDtos.ReviewRequest request) {
        var state = owned(id);
        AiRuntimeManage.ModelSnapshot model;
        AiVisualizationDtos.Open open;
        synchronized (state) {
            if (!(scene(state.view.scene()) instanceof AiVisualizationScene) || state.opening == null
                    || state.active != null && state.active.active()) throw AiErrors.error("scope_changed");
            open = state.opening.visualization();
            if (open == null || open.components() != null && !open.components().isEmpty()) throw AiErrors.error("invalid");
            var run = run(state, execution);
            if (run.task.latest != run || run.task.historyVersion != state.historyVersion)
                throw AiErrors.error("scope_changed");
            if ("guide".equals(open.action()) && "palette".equals(open.purpose())) {
                // A reference is explicitly picked by the author. It is not an applicable canvas proposal.
                authorized(state, () -> { check(state); run.stream.verifyDelivery(); return null; });
                if (!Objects.equals(request.contextVersion(), state.view.contextVersion())
                        || !Objects.equals(request.draftVersion(), state.view.draftVersion())
                        || !"COMPLETED".equals(run.status) || run.result == null || run.result.visualization() == null
                        || run.result.visualization().guidance() == null || run.result.visualization().guidance().style() == null)
                    throw AiErrors.error("scope_changed");
            } else {
                if (!"create".equals(open.action())) throw AiErrors.error("invalid");
                var result = checkApplication(id, execution, new Application(request.contextVersion(), request.draftVersion()));
                if (result.visualization() == null || result.visualization().charts() == null || result.visualization().charts().isEmpty())
                    throw AiErrors.error("scope_changed");
            }
            model = run.stream.model();
        }
        // Never hold the editor session lock across a network request. Runtime rechecks the live scope on dispatch.
        return runtime.getObject().prepareReview(id, request.contextVersion(), execution, model, state.context.resourceId(),
                open, request.thumbnail());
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
                    || state.active != null && state.active.active())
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
        if (run.active()) throw AiErrors.error("invalid");
        return run.suggestions.entrySet().stream()
                .filter(entry -> entry.getValue().equals(candidateId))
                .findFirst()
                .map(entry -> entry.getKey().asCandidate(entry.getValue(), ""))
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
        run.ticket.check();
        long now = System.currentTimeMillis();
        String expired = expiryReason(run, now);
        if (expired != null) throw AiErrors.error(expired);
        if (run.state.expired()) throw AiErrors.error("scope_changed");
    }
    private void append(Run run, String text) {
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            progress(run);
            run.checkEventCapacity();
            if (run.text.length() + text.length() > 262144) throw AiErrors.error("output_limit");
            if (run.editorConversation && !run.text.isEmpty() && !run.events.isEmpty() && run.events.getLast().tool() != null) run.text.append("\n\n");
            run.text.append(text);
            if (!scene(run.state.view.scene()).structuredAnswer())
                run.events.add(new Event(++run.sequence, "TEXT", text, null));
        }
    }
    private enum AnswerSource { MODEL_TEXT, TOOL_RESULT, REQUEST_LIMIT, DRAFT_SELECTION, NATIVE_PLACEMENT, NATIVE_ANALYSIS }
    private void complete(Run run) {
        var scene = scene(run.state.view.scene());
        if (scene instanceof AiVisualizationScene visual && run.stream instanceof AiRuntimeManage.Streaming stream) {
            try {
                recoverVisualizationAnalysis(run, stream, visual);
                proposeVisualization(run, stream, visual, false);
                return;
            } catch (RuntimeException failure) {
                fail(run, failure);
                return;
            }
        }
        if (scene instanceof AiVisualizationReadScene reading
                && reading.plansAnalysis(run.state.context) && run.stream instanceof AiRuntimeManage.Streaming stream) {
            delegateAnalysis(run, stream, reading);
            return;
        }
        complete(run, AnswerSource.MODEL_TEXT, null);
    }

    /** Validate the whole answer before dispatching a specialist. Chart reads, like page exploration,
     * must be cancellable and cannot run under the state monitor. A final delivery guard runs afterwards. */
    private boolean reviewSections(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                   String answer) {
        var review = run.task.visualization.sectionReview(answer, run.task.request.text());
        if (review == null) return false;
        var proposal = review.prompt();
        var budget = visualizationBudget(stream);
        if (!budget.canExplore(proposal)) return false;
        visualizationStage(run, "VISUALIZATION_SECTIONS");
        var buffer = new StringBuilder();
        stream.reviewSections(analysisPrompt(proposal), budget.explorationDeadline(), () -> progress(run), delta -> {
            if (buffer.length() + delta.length() > 4096) throw AiErrors.error("response_invalid");
            buffer.append(delta);
        }, () -> resumeSections(run, stream, scene, review, buffer.toString()), failure -> {
            if (optionalAnalysisFailure(failure)) resumeSections(run, stream, scene, review, null);
            else fail(run, failure);
        });
        return true;
    }

    private void resumeSections(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                ScreenSectionReview review, String response) {
        try {
            synchronized (run.state) {
                if (!"RUNNING".equals(run.status)) return;
                progress(run);
                authorized(run.state, () -> { stream.verifyDelivery(); return null; });
                run.text = new StringBuilder(review.revise(response));
            }
            // Rejoin the normal compiler, permission checks and data review.
            proposeVisualization(run, stream, scene, false);
        } catch (RuntimeException failure) {
            fail(run, failure);
        }
    }

    private void proposeVisualization(Run run, AiRuntimeManage.Streaming stream, AiVisualizationScene scene,
                                      boolean artworkReviewed) {
        String answer;
        Result result;
        Result proposal;
        AiVisualizationScene.BindingCheck check;
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            progress(run);
            authorized(run.state, () -> { stream.verifyDelivery(); return null; });
            if (run.text.toString().isBlank()) throw AiErrors.error("response_invalid");
            if (run.repair != null) {
                String reply = run.text.toString();
                try {
                    run.text = new StringBuilder(run.repair.merge(reply));
                } catch (AiConversationScene.InvalidAnswer invalid) {
                    run.text = new StringBuilder(run.repair.retainedDraft(reply));
                    throw invalid;
                }
                run.repair = null;
            }
            String proposed = run.text.toString();
            run.task.visualization.confirmReportScope(proposed, run.task.request.text());
            // Resolve omissions against the original sections before allocating a new panel.
            if (!artworkReviewed && reviewSections(run, stream, scene, proposed)) return;
            answer = run.task.visualization.completeBindings(proposed, run.state.context, run.attemptNumber > 1);
            if (!answer.equals(proposed)) run.text = new StringBuilder(answer);
            if (!artworkReviewed) {
                var artwork = scene.artworkReview(run.state.context, answer);
                if (artwork != null) {
                    // Only drawing fields can change. The original placement and
                    // permissions are checked again by the ordinary proposal path.
                    draw(run, artwork, null, () -> {
                        run.text = new StringBuilder(artwork.reviewedProposal());
                        proposeVisualization(run, stream, scene, true);
                    });
                    return;
                }
            }
            var target = run.state.view;
            proposal = withEditorContext(run, () -> scene.result(run.state.context, answer, run.resultTools,
                    target.editorId(), target.draftVersion(), run.attemptNumber <= 2));
        }
        // Native year labels are verified per authorized scope, outside the
        // session monitor, before the same bindings reach layout and review.
        var scoped = withEditorContext(run, () -> scene.confirmReferenceYears(run.state.context, proposal,
                stream.deadline(), () -> progress(run)));
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            progress(run);
            result = run.task.visualization.refine(scene, run.state.context, scoped, answer, run.attemptNumber > 1);
            // An invalid binding can consume a correction before any page reaches
            // validation. Reserve subsequent attempts for required corrections.
            boolean reviewPresentation = run.attemptNumber == 1 && visualizationBudget(stream).remainingRequests() > 1;
            check = run.task.visualization.validate(scene, run.state.context, result, answer, reviewPresentation);
        }
        if (check != null) {
            var analysis = withEditorContext(run, () -> {
                progress(run);
                stream.verifyDelivery();
                return check.run(stream.deadline(), () -> progress(run), explorationProgress(run));
            });
            synchronized (run.state) {
                progress(run);
                run.task.visualization.observed(analysis);
            }
        }
        synchronized (run.state) {
            if (!"RUNNING".equals(run.status)) return;
            progress(run);
            authorized(run.state, () -> { stream.verifyDelivery(); return null; });
            if (!advanceVisualization(run, stream, scene, answer, result, false))
                complete(run, AnswerSource.MODEL_TEXT, null, result);
        }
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
            // A missing period cannot be recovered by a narrative. Return the verified
            // coverage immediately rather than inviting conclusions about unseen data.
            if (analysis.missingPeriods()) {
                complete(run, AnswerSource.NATIVE_ANALYSIS, null, analysis.verified());
                return;
            }
            var prompt = visualizationPrompt(analysis.instruction(), analysis.input());
            var body = new StringBuilder();
            stream.recovery().usage().stage("interpret");
            java.util.function.Consumer<Throwable> unavailable = failure -> {
                if (analysis.verified() != null && VisualizationOrchestrator.optionalAnalysisFailure(failure))
                    complete(run, AnswerSource.NATIVE_ANALYSIS, null, analysis.verified());
                else fail(run, failure);
            };
            try {
                stream.delegate(prompt, stream.deadline(), () -> progress(run), delta -> {
                    if (body.length() + delta.length() > 65536) throw AiErrors.error("response_invalid");
                    body.append(delta);
                }, () -> {
                    try {
                        var result = analysis.finish().apply(body.toString());
                        complete(run, AnswerSource.MODEL_TEXT, null, result);
                    } catch (RuntimeException failure) {
                        unavailable.accept(failure);
                    }
                }, unavailable);
            } catch (RuntimeException failure) {
                unavailable.accept(failure);
            }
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
                if (source != AnswerSource.MODEL_TEXT && run.stream instanceof AiRuntimeManage.ToolStreaming stream) {
                    String tail = stream.finishText();
                    if (!tail.isEmpty()) run.transcript.add(AiToolProtocol.Message.text("assistant", tail));
                }
                if (source == AnswerSource.MODEL_TEXT && run.text.toString().isBlank()) throw AiErrors.error("response_invalid");
                var target = run.state.view;
                var scene = scene(target.scene());
                String modelAnswer = finalText != null && scene.editorConversation() ? finalText : run.text.toString();
                Result result = prepared != null ? prepared : run.reusedSuggestion;
                if (result == null) {
                    Supplier<Result> decode = () -> scene.result(run.state.context, modelAnswer, run.resultTools,
                            target.editorId(), target.draftVersion());
                    result = scene instanceof AiVisualizationScene ? withEditorContext(run, decode) : decode.get();
                }
                if (result.visualization() != null && scene instanceof AiVisualizationScene visual) {
                    result = run.task.visualization.deliver(result, run.task.request.text(), run.task.editorLocale);
                    result = visual.retainAnalysis(run.state.context, modelAnswer, result);
                }
                String answer = modelAnswer;
                var confirmed = run.suggestions.get(result.asCandidate(null, ""));
                if (source == AnswerSource.REQUEST_LIMIT && !scene.applicable(result)) {
                    terminate(run, "FAILED", "step_limit");
                    return;
                }
                if (!run.editorConversation && !run.state.retired
                        && run.task.historyVersion == run.state.historyVersion) {
                    run.state.history.clear();
                    run.state.toolHistory.clear();
                    if (run.stream instanceof AiRuntimeManage.ToolStreaming) {
                        var completed = new ArrayList<>(run.transcript);
                        completed.set(run.task.input.messages().size() - 1, AiToolProtocol.Message.text("user", run.question));
                        run.state.toolHistory.addAll(completed.stream().filter(message -> !"system".equals(message.role())).toList());
                    } else {
                        var original = run.task.prompt.getInstructions();
                        run.state.history.addAll(original.subList(1, original.size() - 1));
                        run.state.history.add(new UserMessage(run.task.request.text()));
                        run.state.history.add(new AssistantMessage(run.text.toString()));
                    }
                    run.task.historyVersion = ++run.state.historyVersion;
                }
                run.state.turns++;
                run.result = confirmed == null ? result : result.asCandidate(confirmed, answer);
                terminate(run, "COMPLETED", null);
            } catch (RuntimeException failure) { fail(run, failure); }
        }
    }

    /** Attribute historical messages without promoting stale metadata to the current tool scope. */
    private String instruction(State state, Map<String, Object> facts) {
        var business = scene(state.view.scene());
        String instructions = state.context.instruction();
        if (business instanceof AiVisualizationScene) instructions = VisualizationOrchestrator.jsonInstruction(instructions);
        if (!facts.isEmpty()) instructions += "\n" + AiToolProtocol.result(facts);
        var shared = business.sharedPrompt();
        if (shared != null) {
            String locale = LocaleContextHolder.getLocale().toLanguageTag();
            instructions = shared.text + "\n\n" + instructions + "\n\n"
                    + AiPromptResources.section("conversation.md", "editorLocale").formatted(locale);
        }
        if (state.suggestionOrigin != null)
            instructions += "\n" + AiToolProtocol.result(Map.of("suggestionOrigin", targetData(state.suggestionOrigin)));
        if (state.historyTargets.isEmpty()) return instructions;
        var ranges = new ArrayList<Map<String, Object>>();
        int start = 0;
        for (var target : state.historyTargets) {
            ranges.add(Map.of("fromInclusive", start,
                    "toExclusive", target.endExclusive(), "target", targetData(target.context())));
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
    private ArrayList<Message> promptHistory(State state, Map<String, Object> facts) {
        var messages = new ArrayList<Message>();
        messages.add(new SystemMessage(instruction(state, facts)));
        messages.addAll(state.history);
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
    private String currentQuestion(State state, Turn request, List<String> previousReadTables) {
        String question = request.text();
        var scene = scene(state.view.scene());
        if (scene.editorConversation()) {
            var envelope = new LinkedHashMap<String, Object>();
            var answers = state.stepHistory.answers();
            if (!answers.isEmpty()) envelope.put("earlierDialogue", EditorDialogue.project(answers));
            if (!previousReadTables.isEmpty()) envelope.put("previousReadTables", previousReadTables);
            var choice = request.choice();
            if (choice != null) {
                if (answers.isEmpty() || choice.answerNumber() != answers.size() || choice.optionNumber() < 1)
                    throw AiErrors.error("invalid");
                var previous = answers.getLast().dialogue();
                if (previous == null || !"COMPLETED".equals(previous.facts().get("status"))
                        || choice.text() == null || choice.text().isBlank() || !previous.text().contains(choice.text()))
                    throw AiErrors.error("invalid");
                envelope.put("choice", choice);
            }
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
            if (!envelope.isEmpty() || state.opening.previousSessionId() != null) {
                envelope.put("currentTarget", targetData(state.context));
                envelope.put("userMessage", question);
                try { return JSON.writeValueAsString(envelope); }
                catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("invalid"); }
            }
        }
        if ((request.generationBasis() != null || request.choice() != null) && !scene.editorConversation()) throw AiErrors.error("invalid");
        if (state.historyTargets.isEmpty()) return question;
        try { return JSON.writeValueAsString(Map.of("currentTarget", targetData(state.context), "userMessage", question)); }
        catch (com.fasterxml.jackson.core.JsonProcessingException invalid) { throw AiErrors.error("invalid"); }
    }
    private AiToolProtocol.Input toolInput(State state, String system, String question, List<AiToolProtocol.Definition> definitions) {
        var messages = new ArrayList<AiToolProtocol.Message>();
        messages.add(AiToolProtocol.Message.text("system", system));
        // A session's text-only synchronous history remains compatible when its first tool run starts.
        if (state.toolHistory.isEmpty()) for (Message message : state.history)
            messages.add(AiToolProtocol.Message.text(message.getMessageType().getValue(), message.getText()));
        else messages.addAll(state.toolHistory);
        messages.add(AiToolProtocol.Message.text("user", question));
        return new AiToolProtocol.Input(messages, definitions);
    }
    @Override public void authorizeToolInput(AiExecutionContext context, AiToolProtocol.Input input) {
        authorize(context);
        State state = runtimeState(context);
        if (state == null) throw AiErrors.error("scope_changed");
        if (scene(state.view.scene()).editorConversation() && input.tools().equals(List.of(EditorStepSearch.TOOL))) return;
        // An older task can be retried with the original tool set even after new answers were recorded.
        if (!scene(state.view.scene()).tools(state.context).equals(input.tools()) && !availableTools(state).equals(input.tools()))
            throw AiErrors.error("scope_changed");
    }
    private List<AiToolProtocol.Definition> availableTools(State state) {
        var scene = scene(state.view.scene());
        var business = scene.tools(state.context);
        if (scene.structuredAnswer() || !scene.editorConversation() || business.isEmpty() && state.stepHistory.size() == 0) return business;
        var tools = new ArrayList<>(business);
        tools.add(EditorStepSearch.TOOL);
        return tools;
    }
    private void toolEvent(Run run, AiToolProtocol.Call call, String status, Map<String, String> arguments, String result, String error) {
        synchronized (run.state) {
            progress(run);
            run.checkEventCapacity();
            var scene = scene(run.state.view.scene());
            var tool = new Tool(call.id(), call.name(), status, arguments, result);
            run.lastTool = call.name();
            String proposed = scene.proposedContent(call.name(), arguments);
            if (proposed != null) run.proposedContent = proposed;
            if (result != null && "SUCCEEDED".equals(status)) run.resultTools.add(tool);
            long sequence = ++run.sequence;
            if (scene.editorConversation()) {
                String visibleId = scene.hideToolInputs() ? String.valueOf(run.toolSteps) : call.id();
                var visibleArguments = scene.hideToolInputs() ? Map.<String, String>of() : arguments;
                run.steps.put(visibleId, new AiConversationScene.HistoricalStep(run.toolSteps, call.id(), call.name(),
                        status, arguments, result, error));
                String visible = result == null || scene.hideToolInputs() && !"SUCCEEDED".equals(status)
                        ? null : scene.visibleToolResult(call.name(), result, run.task.editorLocale);
                com.fasterxml.jackson.databind.JsonNode projection = null;
                try { if (visible != null) projection = JSON.readTree(visible); }
                catch (java.io.IOException nonJson) { /* Some tools return plain text. */ }
                String outcome = projection == null ? null : projection.path("status").asText(null);
                Integer fields = null;
                if (projection != null) {
                    if (projection.path("fieldCount").isInt()) fields = projection.path("fieldCount").intValue();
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
            var priorSuggestion = requests.getFirst().priorSuggestion();
            if (priorSuggestion != null) {
                complete(run, AnswerSource.TOOL_RESULT, step.text(), priorSuggestion);
                return;
            }
            var results = new HashMap<String, String>();
            boolean deferAlternatives = false;
            for (var request : requests) {
                // The first call was authorized at receipt. Recheck before even exposing the next tool's STARTED event.
                if (!results.isEmpty())
                    authorized(run.state, () -> { check(run.state); stream.verifyStep(); return null; });
                String result = request.feedback();
                if (deferAlternatives) result = AiToolProtocol.result(Map.of("status", "DEFERRED"));
                if (result == null) {
                    result = executeTool(run, stream, scene, request, formulaBatch);
                    if (result == null) { complete(run, AnswerSource.TOOL_RESULT, ""); return; }
                    // Only an invalid formula warrants trying another alternative in this batch.
                    // A continuation needs a paired result even for calls that did not run.
                    deferAlternatives = formulaBatch && !AiToolProtocol.invalidResult(result);
                } else {
                    checkToolResult(run, stream, result);
                }
                results.put(request.call().id(), result);
            }
            // When all alternatives failed validation, asking for another batch costs one correction round.
            if (formulaBatch && !deferAlternatives && !stream.recovery().correct(requests.getLast().canonical())) {
                complete(run, AnswerSource.TOOL_RESULT, "");
                return;
            }
            synchronized (run.state) {
                progress(run);
                run.transcript.add(stream.continuation(step));
                for (var call : step.calls())
                    run.transcript.add(AiToolProtocol.Message.result(call, results.get(call.id())));
            }
            // The previous response/permit is already closed. Enqueue the next step, without waiting on this worker.
            var input = new AiToolProtocol.Input(run.transcript, run.task.input.tools());
            stream.send(input, () -> progress(run), text -> append(run, text), next -> toolStep(run, next), failure -> fail(run, failure));
        } catch (RuntimeException failure) { fail(run, failure); }
    }
    private record PreparedCall(AiToolProtocol.Call call, AiToolProtocol.Definition definition,
                                Map<String, String> arguments, String canonical, String feedback,
                                boolean followUp, Result priorSuggestion) {}

    /** Check the whole response before any of its tools touch business metadata. Called under the state lock. */
    private List<PreparedCall> prepareCalls(Run run, AiRuntimeManage.ToolStreaming stream, AiConversationScene scene,
                                             List<AiToolProtocol.Call> calls, boolean formulaBatch) {
        var prepared = new ArrayList<PreparedCall>(calls.size());
        // Reject an undeclared operation before reserving correction rounds for any other item in this batch.
        var definitions = calls.stream().map(call -> AiToolProtocol.declared(run.task.input.tools(), call)).toList();
        for (int i = 0; i < calls.size(); i++) {
            var call = calls.get(i);
            // Unexecuted corrections and deferrals can reuse an ID. An actual execution owns it for this attempt.
            if (run.toolIds.contains(call.id()))
                throw AiToolProtocol.duplicateCallId();
            var definition = definitions.get(i);
            AiToolProtocol.Arguments parsed;
            try { parsed = AiToolProtocol.parseArguments(definition, call); }
            catch (AiErrors.Failure malformed) {
                if (formulaBatch || !"tool_arguments_invalid".equals(malformed.safeCode())) throw malformed;
                String feedback = AiToolProtocol.correction(call, stream.recovery(), run.invalidRequests, malformed);
                prepared.add(new PreparedCall(call, definition, Map.of(), null, feedback, false, null));
                continue;
            }
            var arguments = parsed.values();
            stream.checkArguments(arguments);
            String canonical = call.name() + ":" + new TreeMap<>(arguments);
            String feedback = null;
            if (formulaBatch && (definition.retrySafety() != AiToolProtocol.RetrySafety.READ_ONLY || scene.proposedContent(call.name(), arguments) == null))
                throw AiErrors.diagnostic("tool_combination_invalid", "TOOL_VALIDATION", "delta.tool_calls", "invalid_alternatives");
            if (!formulaBatch && calls.size() > 1 && (definition.retrySafety() != AiToolProtocol.RetrySafety.READ_ONLY
                    || scene.proposedContent(call.name(), arguments) != null)) {
                // A proposal submitted alongside a read cannot have incorporated that read's result.
                feedback = AiToolProtocol.result(Map.of("status", "DEFERRED", "message",
                        AiPromptResources.section("conversation.md", "deferredCall")));
            }
            if (feedback == null && !run.retainedFailures.containsKey(canonical)) {
                if (formulaBatch) {
                    if (run.toolRequests.contains(canonical))
                        throw AiToolProtocol.repeatedRequest();
                } else {
                    boolean newRequest = run.toolRequests.add(canonical);
                    // The model may reformat an earlier, already verified suggestion.
                    if (calls.size() == 1 && scene instanceof AiDatasetSqlScene && "propose_sql".equals(call.name())) {
                        var prior = run.suggestions.keySet().stream()
                                .filter(candidate -> AiDatasetSqlScene.matchesPreview(candidate, arguments.get("sql")))
                                .findFirst().orElse(null);
                        if (prior != null && !parsed.followUp())
                            return List.of(new PreparedCall(call, definition, arguments, canonical, null, false, prior));
                        // A text-only conclusion must keep the selected card and its evidence until another proposal.
                        run.reusedSuggestion = prior;
                        if (prior != null && newRequest) {
                            // Continue the explanation with the original verdict. Exact loops still hit the guard below.
                            var previous = run.resultTools.reversed().stream()
                                    .filter(tool -> call.name().equals(tool.name()) && prior.sql().equals(tool.parameters().get("sql")))
                                    .findFirst().orElseThrow(AiToolProtocol::repeatedRequest);
                            run.proposedContent = prior.sql();
                            feedback = scene.modelToolResult(call.name(), previous.result());
                        }
                    }
                    if (!newRequest && definition.retrySafety() == AiToolProtocol.RetrySafety.READ_ONLY
                            && Set.of("list_dialect_topics", "read_dialect_guide").contains(call.name())) {
                        // One replay per successful read, even when the model alternates between several topics.
                        var previous = run.resultTools.reversed().stream()
                                .filter(tool -> call.name().equals(tool.name()) && arguments.equals(tool.parameters()))
                                .findFirst().orElseThrow(AiToolProtocol::repeatedRequest);
                        if (!run.replayedDialectReads.add(previous.callId())) throw AiToolProtocol.repeatedRequest();
                        feedback = scene.modelToolResult(call.name(), previous.result());
                    } else if (!newRequest && !("dataset-sql".equals(scene.code())
                            && Set.of("search_registered_tables", "search_physical_tables").contains(call.name()))) {
                        throw AiToolProtocol.repeatedRequest();
                    }
                    run.toolIds.add(call.id());
                }
            }
            prepared.add(new PreparedCall(call, definition, arguments, canonical, feedback, parsed.followUp(), null));
        }
        if (!formulaBatch && calls.size() > 1) prepared.sort(Comparator.comparingInt(request -> scene.toolBatchOrder(request.call().name())));
        return prepared;
    }

    private static void checkToolResult(Run run, AiRuntimeManage.ToolStreaming stream, String result) {
        // Editors bound each result here and the entire request (including prior results) at send time.
        if (run.editorConversation) AiToolProtocol.checkResultSize(result);
        else stream.result(result);
    }

    /** Return feedback for the next model request, or null when the tool outcome completes the answer. */
    private String executeTool(Run run, AiRuntimeManage.ToolStreaming stream, AiConversationScene scene, PreparedCall request, boolean formulaBatch) {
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
                    checkToolResult(run, stream, feedback);
                    return feedback;
                }
                return null;
            }
            if (formulaBatch) {
                // Later alternatives may be skipped after a pass or clarification. Reserve only actual executions.
                run.toolIds.add(call.id());
                run.toolRequests.add(canonical);
            }
            // Only editor conversations separate the surrounding text into paragraphs.
            if (run.editorConversation) stream.finishText();
            run.toolSteps++;
        }
        toolEvent(run, call, "STARTED", arguments, null, null);
        String result = null;
        String modelResult;
        boolean finish = false;
        boolean retained;
        boolean invalid;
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
            if (result == null) throw AiErrors.error("tool_result_invalid");
            modelResult = scene.modelToolResult(call.name(), result);
            // A proposal must fit the result budget before it becomes an applicable suggestion.
            checkToolResult(run, stream, modelResult);
            if (scene.editorConversation() && scene.proposedContent(call.name(), arguments) != null) {
                synchronized (run.state) {
                    progress(run);
                    var target = run.state.view;
                    // Use the same scene result rules as completion, with evidence as it was at this proposal.
                    var toolsAtProposal = new ArrayList<>(run.resultTools);
                    toolsAtProposal.add(new Tool(call.id(), call.name(), "SUCCEEDED", arguments, result));
                    var candidate = scene.result(run.state.context, "", toolsAtProposal, target.editorId(), target.draftVersion());
                    if (scene.applicable(candidate)) {
                        run.suggestions.computeIfAbsent(candidate, ignored -> UUID.randomUUID().toString());
                        recorded = true;
                        finish = !request.followUp();
                        toolEvent(run, call, "SUCCEEDED", arguments, result, null);
                    }
                }
            }
            retained = scene.retainToolFailure(call.name(), result);
            // Alternatives already belong to this reply. Testing another one needs no model correction round.
            invalid = !formulaBatch && AiToolProtocol.invalidResult(result);
            if (invalid && !stream.recovery().correct(canonical)) {
                if (!retained) throw AiErrors.error(scene.invalidToolResultCode(call.name(), result));
                finish = true;
            }
        } catch (RuntimeException failure) {
            // Recovery and the audited tool steps retain the original cause. These errors concern a tool dependency.
            if (result == null && definition.retrySafety() == AiToolProtocol.RetrySafety.UNKNOWN)
                failure = AiErrors.error("outcome_unknown");
            else if (failure instanceof AiErrors.Failure known) {
                failure = switch (known.safeCode()) {
                    case "connection_failed", "dns_failed", "tls_failed", "timeout", "model_idle_timeout",
                            "provider_rate_limit", "provider_unavailable", "provider_rejected", "provider_authentication" ->
                            AiErrors.diagnostic("tool_execution_failed", "TOOL", null, known.safeCode());
                    default -> failure;
                };
            }
            if (failure instanceof AiErrors.Failure known && Set.of("tool_result_limit", "tool_result_invalid").contains(known.safeCode()))
                result = null;
            if (!recorded && (!(failure instanceof AiErrors.Failure known) || !Set.of("forbidden", "scope_changed", "conflict").contains(known.safeCode())))
                toolEvent(run, call, "FAILED", arguments, result, failure instanceof AiErrors.Failure reason ? reason.safeCode() : "upstream_failed");
            if (run.editorConversation && failure instanceof AiErrors.Failure known && "tool_result_limit".equals(known.safeCode())
                    && definition.retrySafety() == AiToolProtocol.RetrySafety.READ_ONLY && !definition.editorProposal()
                    && !"revalidate_current_formula".equals(call.name())) {
                authorized(run.state, () -> { check(run.state); stream.verifyStep(); return null; });
                return AiToolProtocol.result(Map.of("status", "TOOL_RESULT_LIMIT", "message",
                        AiPromptResources.section("conversation.md", "oversizedRead")));
            }
            throw failure;
        }
        synchronized (run.state) {
            progress(run);
            if (!recorded) toolEvent(run, call, "SUCCEEDED", arguments, result, null);
            if (retained) run.retainedFailures.put(canonical, run.resultTools.getLast());
            else if (invalid && definition.retrySafety() == AiToolProtocol.RetrySafety.READ_ONLY) {
                // New evidence can make a rejected read or proposal valid. IDs and correction budgets still apply.
                run.toolRequests.remove(canonical);
            }
        }
        return finish ? null : modelResult;
    }
    private boolean recoverPlacement(Run run, String code) {
        var state = run.state;
        if (run.attemptedNativePlacement || !"RUNNING".equals(run.status) || state.opening == null
                || state.opening.visualization() == null || !"arrange".equals(state.opening.visualization().action())
                || !(scene(state.view.scene()) instanceof AiVisualizationScene visual)) return false;
        boolean exhaustedCorrection = "response_invalid".equals(code) && run.attemptNumber > 1;
        if (!exhaustedCorrection && !Set.of("connection_failed", "provider_rate_limit", "provider_unavailable",
                "model_idle_timeout", "response_empty", "response_incomplete").contains(code)) return false;
        run.attemptedNativePlacement = true;
        progress(run);
        authorized(state, () -> { run.stream.verifyDelivery(); return null; });
        var candidate = withEditorContext(run, () -> visual.recoverPlacement(state.context,
                state.view.editorId(), state.view.draftVersion()));
        if (candidate.isEmpty()) return false;
        var recovery = run.stream.recovery();
        recovery.execute("TOOL", run.stream.deadline(), () -> progress(run), () -> true, () ->
                recovery.tool(UUID.randomUUID().toString(), "use_verified_native_layout", Map.of("reason", code),
                        () -> AiToolProtocol.result(Map.of("status", "FALLBACK"))));
        visualizationStage(run, "VISUALIZATION_VERIFIED_LAYOUT");
        complete(run, AnswerSource.NATIVE_PLACEMENT, "", candidate.get());
        return true;
    }

    private void fail(Run run, Throwable failure) {
        synchronized (run.state) {
            if (!run.active()) return;
            if (failure instanceof AiConversationScene.InvalidAnswer invalid) {
                run.correction = invalid.getMessage();
                run.alternative = invalid.alternative();
                failure = AiErrors.error("response_invalid");
            }
            String error = AiErrors.taskCode(failure);
            try {
                if (recoverPlacement(run, error)) return;
            } catch (RuntimeException stopped) {
                failure = stopped;
                error = AiErrors.taskCode(stopped);
            }
            if ("step_limit".equals(error) && run.stream instanceof AiRuntimeManage.ToolStreaming
                    && !scene(run.state.view.scene()).editorConversation())
                complete(run, AnswerSource.REQUEST_LIMIT, "");
            else if (Set.of("forbidden", "scope_changed").contains(error))
                invalidate(run.state, true, "SESSION_INVALIDATED", error);
            else terminate(run, "FAILED", error, null, failure);
        }
    }
    private static Map<String, Object> answerFacts(State state, int number, String status, Turn request,
                                                    Map<String, Object> turnFacts, Collection<Result> delivered, Result result) {
        var facts = new LinkedHashMap<>(turnFacts);
        facts.put("answerNumber", number);
        facts.put("status", status);
        facts.put("target", targetData(state.context));
        if (request != null && request.generationBasis() != null) facts.put("generationBasis", request.generationBasis());
        if (request != null && request.choice() != null) {
            var choice = request.choice();
            facts.put("choice", new ReplyChoice(choice.answerNumber(), choice.optionNumber(), EditorDialogue.excerpt(choice.text())));
        }
        if (state.suggestionOrigin != null) facts.put("suggestionOrigin", targetData(state.suggestionOrigin));
        // Match the editor's #N to the final card, or the last delivered card after interruption.
        var cards = new ArrayList<>(delivered);
        Result primary = cards.isEmpty() ? null : cards.getLast();
        if (result != null && (result.sql() != null || result.calcField() != null)) {
            primary = result.asCandidate(null, "");
            if (!cards.contains(primary)) cards.add(primary);
        }
        var suggestions = new ArrayList<Map<String, Object>>();
        for (var card : cards) {
            String id = card.equals(primary) ? "#" + number : "#" + number + "." + (suggestions.size() + 1);
            var summary = new LinkedHashMap<String, Object>();
            summary.put("number", id);
            summary.put("validation", card.sql() != null ? Objects.toString(card.sqlValidation(), "NOT_RUN") : card.calcField().validation());
            if ("parameters_skipped".equals(card.sqlValidationReason())) summary.put("reason", card.sqlValidationReason());
            summary.put("text", EditorDialogue.excerpt(card.sql() != null ? card.sql() : card.calcField().expression()));
            suggestions.add(summary);
        }
        if (!suggestions.isEmpty()) facts.put("suggestions", suggestions);
        return facts;
    }

    private static void recordAnswer(Run run, String status) {
        var state = run.state;
        var facts = answerFacts(state, run.answerNumber, status, run.task.request,
                run.task.turnFacts, run.suggestions.keySet(), run.result);
        if (run.retryOf != null) facts.put("retryOf", run.retryOf);
        if (!run.steps.isEmpty()) facts.put("steps", run.steps.values().stream()
                .map(step -> Map.of("number", step.number(), "action", step.name(), "status", step.status())).toList());
        // Keep model-only component aliases and failed drafts out of the visible conversation.
        String answer = run.result != null && run.result.visualization() != null ? run.result.text()
                : state.opening.visualization() != null ? "" : run.text.toString();
        state.stepHistory.complete(run.stream.executionId(), List.copyOf(run.steps.values()),
                new EditorDialogue.Exchange(run.task.request.text(), answer, facts));
        state.selectedSuggestion = run.task.selectedSuggestion;
        if ("COMPLETED".equals(status) && !run.task.synchronousHistory && run.task.toolConversation) state.editor.toolHistory = true;
        state.retryContinuation = run.retryOf == null ? null : run.stream.executionId();
        // The editor records its answer after result delivery. A proposal belongs to this
        // completed revision and goes stale as soon as a later turn changes the revision.
        run.task.historyVersion = ++state.historyVersion;
    }

    private void terminate(Run run, String status, String error) {
        terminate(run, status, error, null);
    }
    private void terminate(Run run, String status, String error, String cancellationReason) {
        terminate(run, status, error, cancellationReason, null);
    }
    private void terminate(Run run, String status, String error, String cancellationReason, Throwable cause) {
        if (!run.active()) return;
        boolean queued = "QUEUED".equals(run.status);
        waiting.remove(run); run.begin = null;
        var usage = run.stream.recovery().usage();
        run.metering = usage.finish(Math.max(0, System.currentTimeMillis() - run.ticket.acceptedAt()));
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
        if (!run.state.closed && run.state.editor != null) recordAnswer(run, status);
        run.steps.clear();
        run.status = status; run.events.add(new Event(++run.sequence, status, null, AiErrors.conversationCode(error, cause), null,
                usage.modelRequests(), usage.maxModelRequests()));
        if (run.task.synchronousHistory) run.state.notifyAll();
        if (run.state.active == run) {
            run.state.keepUntil = System.currentTimeMillis() + run.leaseMillis;
            run.state.active = null; run.state.executing.set(false);
        }
        run.repair = null;
        run.resultTools.clear(); run.tools = null; run.question = null; run.transcript = new ArrayList<>(); run.toolIds.clear(); run.toolRequests.clear(); run.retainedFailures.clear();
        run.replayedDialectReads.clear();
        try {
            boolean diagnosed = "FAILED".equals(status) || "SESSION_INVALIDATED".equals(cancellationReason) && cause != null;
            var details = diagnosed ? AiErrors.diagnostics(error, cause, queued ? "QUEUE" : run.stream.recovery().progress().stepKind()) : null;
            run.stream.finishAudit(status, cancellationReason, diagnosed ? error : null, details);
        }
        finally { run.stream.close(); }
    }
    private void invalidate(State state) {
        invalidate(state, false);
    }
    private void invalidate(State state, boolean revoked) {
        invalidate(state, revoked, "SESSION_INVALIDATED");
    }
    private void invalidate(State state, boolean revoked, String cancellationReason) {
        invalidate(state, revoked, cancellationReason, null);
    }
    private void invalidate(State state, boolean revoked, String cancellationReason, String permissionError) {
        synchronized (state) {
            if (state.closed) return;
            state.endedOffline = !revoked && state.editor != null && state.expired();
            if (state.editor != null) offlineExpiry.put(state.view.sessionId(), state.endedOffline);
            state.closed = true;
            if (state.active != null) {
                var run = state.active;
                // A one-shot caller needs the confirmed denial even while queued. Editor recovery retains its own rules.
                if (permissionError != null && run.task.toolConversation && (run.oneShot() || run.stream.recovery().usage().modelRequests() > 0))
                    terminate(run, "CANCELLED", permissionError, cancellationReason,
                            AiErrors.diagnostic(permissionError, "AUTHORIZATION", null, "permission_recheck"));
                else terminate(run, "CANCELLED", "scope_changed", cancellationReason);
            }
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

    private State runtimeState(AiExecutionContext context) {
        String id = context.scope().reference();
        State state = sessions.get(id);
        return state != null ? state : generations.get(id);
    }
    @Override public void authorize(AiExecutionContext context) {
        State state = runtimeState(context);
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
        var state = runtimeState(context);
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
                if (scene(state.view.scene()).editorConversation()) failure = AiErrors.editorPermissionFailure(failure);
                String code = AiErrors.code(failure);
                invalidate(state, true, "SESSION_INVALIDATED",
                        Set.of("forbidden", "permission_unconfirmed", "scope_changed").contains(code) ? code : null);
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
    private record RefusalLookup(String kind, String key, Supplier<String> fingerprint) { }
    private void replayRefusal(AiAccess.Identity owner, RefusalLookup lookup) {
        if (lookup == null || lookup.key() == null) return;
        // Permission checks can remove the session before reject() records the refusal.
        synchronized (sessions) {
            var binding = refusals.get(new OperationKey(owner, lookup.kind(), lookup.key()));
            if (binding != null && !binding.expired(System.currentTimeMillis()) && binding.fingerprint.equals(lookup.fingerprint().get()))
                throw binding.refusal.replay();
        }
    }
    private State owned(String id) {
        return owned(id, null);
    }
    private State owned(String id, RefusalLookup lookup) {
        return owned(id, null, null, null, lookup);
    }
    private State owned(String id, String editor, Long socketActor, String progressExecution) {
        return owned(id, editor, socketActor, progressExecution, null);
    }
    private State owned(String id, String editor, Long socketActor, String progressExecution, RefusalLookup lookup) {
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
            if (Boolean.FALSE.equals(expired)) replayRefusal(owner, lookup);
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
        var scene = code == null ? null : scenes.get(code); if (scene == null || scene.backgroundOnly()) throw AiErrors.unsupported("operation_unavailable"); return scene;
    }
    private String expiryReason(Run run, long now) {
        if (now >= run.stream.deadline() && run.stream.deadline() <= run.lease)
            return "QUEUED".equals(run.status) ? "interactive_queue_timeout" : "execution_timeout";
        if (now >= run.lease) return run.leaseMillis == EDITOR_GRACE_MILLIS ? "connection_interrupted" : "scope_changed";
        return null;
    }
    private void enforceDeadline(Run run, long now) {
        String expired = expiryReason(run, now);
        if (expired == null || !run.active()) return;
        if ("scope_changed".equals(expired)) {
            invalidate(run.state);
            throw AiErrors.error(expired);
        }
        terminate(run, "FAILED", expired);
    }
    private void expire() {
        long now = System.currentTimeMillis();
        operations.entrySet().removeIf(entry -> entry.getValue().expired(now));
        refusals.entrySet().removeIf(entry -> entry.getValue().expired(now));
        sessions.forEach((id, state) -> {
            synchronized (state) {
                if (state.expired()) { invalidate(state); return; }
                // Idle conversations and retained results are reauthorized on use, not polled in storage.
                if (state.active != null) recheck(state.active, now);
            }
        });
    }
    private void recheck(Run run, long now) {
        try {
            enforceDeadline(run, now);
            if (!run.active()) return;
            authorized(run.state, () -> { check(run.state); return null; });
            if ("QUEUED".equals(run.status)) {
                if (!run.oneShot()) pollQueued(run);
            } else if ("RUNNING".equals(run.status)) {
                try { run.ticket.check(); } catch (RuntimeException failure) { fail(run, failure); }
            }
        }
        catch (AiErrors.Failure revoked) { invalidate(run.state); }
        catch (RuntimeException unavailable) { /* Retry transient failures on the next check. */ }
    }
    @PreDestroy public void destroy() {
        synchronized (generations) { expiry.shutdownNow(); }
        generations.values().forEach(this::invalidate);
        sessions.values().forEach(this::invalidate);
        sessions.clear(); operations.clear(); editorOperations.clear(); refusals.clear();
    }
}
