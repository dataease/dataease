package io.dataease.visualization.server;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.dao.entity.CoreAiDraftReceipt;
import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.security.identity.AiAccess;
import io.dataease.api.visualization.VisualizationDraftApi;
import io.dataease.api.visualization.request.VisualizationDraftRequest;
import io.dataease.exception.DEException;
import io.dataease.exception.ErrorCategory;
import io.dataease.resource.move.ResourceMoveGuard;
import io.dataease.visualization.manage.AuthoringCanvasBinder;
import jakarta.persistence.EntityManager;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Objects;
import java.util.Set;

@RestController
@RequestMapping("/visualizationDraft")
public class VisualizationDraftServer implements VisualizationDraftApi {
    private final AiAccess access;
    private final ResourceMoveGuard structure;
    private final EntityManager em;
    private final ObjectMapper mapper;
    private final AiConversationManage conversations;
    private final AuthoringCanvasBinder canvases;
    private final DataVisualizationServer resources;

    public VisualizationDraftServer(AiAccess access, ResourceMoveGuard structure, EntityManager em,
                                   ObjectMapper mapper, AiConversationManage conversations,
                                   AuthoringCanvasBinder canvases, DataVisualizationServer resources) {
        this.access = access;
        this.structure = structure;
        this.em = em;
        this.mapper = mapper;
        this.conversations = conversations;
        this.canvases = canvases;
        this.resources = resources;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED, rollbackFor = Exception.class)
    public String create(VisualizationDraftRequest request) throws Exception {
        var owner = access.capture();
        access.verify(owner, false);
        var input = request.canvas();
        if (!Set.of("dashboard", "dataV").contains(input.busiFlag()) || input.pid() < 0
                || !Objects.equals(input.name(), request.plan().name())) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
        String key = DigestUtils.sha256Hex(owner.actor() + ":" + owner.organization() + ":" + owner.proxy()
                + ":" + owner.deployment().mode() + ":" + request.requestId());
        ObjectNode payload = fingerprintPayload(request);
        String hash = digest(withoutNullProperties(payload));
        // The native creation lock serializes concurrent requests across application nodes.
        // A committed retry may outlive the foreground model session.
        structure.lock();
        var receipt = em.find(CoreAiDraftReceipt.class, key);
        if (receipt != null) {
            if (!receipt.getPayloadHash().equals(hash) && !legacyFingerprintMatches(payload, receipt.getPayloadHash())) {
                throw DEException.of(ErrorCategory.CONFLICT, "i18n_error_conflict");
            }
            resources.requireVisualizationDraftAccess(receipt.getResourceId());
            return receipt.getResourceId().toString();
        }
        var plan = conversations.validateVisualizationApplication(request.proof(), "create",
                input.busiFlag(), input.pid().toString(), request.plan());
        var canvas = canvases.bind(plan, input, request.componentIds());
        resources.checkSaveDestination(canvas);
        String id = resources.saveCanvas(canvas);
        em.persist(new CoreAiDraftReceipt(key, hash, Long.valueOf(id)));
        return id;
    }

    private ObjectNode fingerprintPayload(VisualizationDraftRequest request) {
        try {
            ObjectNode canvas = mapper.valueToTree(request.canvas());
            canvas.set("componentData", mapper.readTree(request.canvas().componentData()));
            canvas.set("canvasStyleData", mapper.readTree(request.canvas().canvasStyleData()));
            var payload = mapper.createObjectNode();
            payload.set("canvas", canvas);
            payload.set("plan", mapper.valueToTree(request.plan()));
            payload.set("ids", mapper.valueToTree(request.componentIds()));
            return payload;
        } catch (java.io.IOException | IllegalArgumentException invalid) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
    }

    private String digest(JsonNode payload) {
        try {
            // ORDER_MAP_ENTRIES_BY_KEYS sorts nested maps as well as the three top-level sections.
            return DigestUtils.sha256Hex(mapper.writer().with(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
                    .writeValueAsBytes(mapper.convertValue(payload, Map.class)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException | IllegalArgumentException invalid) {
            throw DEException.of(ErrorCategory.VALIDATION, "i18n_error_invalid_parameter");
        }
    }

    private JsonNode withoutNullProperties(JsonNode node) {
        if (node.isObject()) {
            var object = mapper.createObjectNode();
            node.fields().forEachRemaining(entry -> {
                if (!entry.getValue().isNull()) object.set(entry.getKey(), withoutNullProperties(entry.getValue()));
            });
            return object;
        }
        if (node.isArray()) {
            var array = mapper.createArrayNode();
            node.forEach(value -> array.add(withoutNullProperties(value)));
            return array;
        }
        return node;
    }

    private boolean legacyFingerprintMatches(ObjectNode payload, String expected) {
        // Original receipts included DTO nulls. The following metric property was added after the first version.
        if (expected.equals(digest(payload))) return true;
        for (var chart : payload.path("plan").path("charts")) for (var metric : chart.path("metrics")) {
            if (metric instanceof ObjectNode object && object.path("percentPoints").isNull()) object.remove("percentPoints");
        }
        return expected.equals(digest(payload));
    }
}
