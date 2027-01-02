package io.dataease.ai.server;

import io.dataease.ai.engine.conversation.AiConversationManage;
import io.dataease.ai.scene.visualization.VisualizationCatalog;
import io.dataease.ai.scene.visualization.VisualizationLinkageEdits;
import io.dataease.ai.scene.visualization.VisualizationOuterParamEdits;
import io.dataease.api.ai.conversation.AiVisualizationApi;
import io.dataease.api.ai.conversation.AiVisualizationTemplate;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class AiVisualizationServer implements AiVisualizationApi {
    private final AiConversationManage conversations;
    private final VisualizationCatalog catalog;

    private final VisualizationLinkageEdits linkages;

    public AiVisualizationServer(AiConversationManage conversations, VisualizationCatalog catalog, VisualizationLinkageEdits linkages) {
        this.linkages = linkages;
        this.conversations = conversations;
        this.catalog = catalog;
    }

    @Override public List<Dataset> catalog(String action, String canvasType, String resourceId, String afterId) {
        return catalog.catalog(action, canvasType, resourceId, afterId);
    }

    @Override public DatasetPage directory(String action, String canvasType, String resourceId, String afterId) {
        return catalog.directory(action, canvasType, resourceId, afterId);
    }

    @Override public TemplateScene reference(TemplateRequest request) {
        return catalog.reference(request);
    }

    @Override public AiVisualizationTemplate template(TemplateRequest request) {
        return catalog.template(request);
    }

    @Override public List<String> ornaments(OrnamentRequest request) {
        return catalog.ornaments(request);
    }

    @Override public List<Dataset> datasetFields(DatasetFieldsRequest request) {
        return catalog.datasetFields(request);
    }

    @Override public ReviewAccess review(String id, String execution, ReviewRequest request) {
        return conversations.prepareVisualizationReview(id, execution, request);
    }

    @Override public Plan validate(String id, String execution, Application request) {
        var proof = new Proof(id, execution, request.contextVersion(), request.draftVersion());
        return conversations.validateVisualizationApplication(proof, request.action(), request.canvasType(), request.resourceId(), request.plan());
    }

    @Override public AppliedLinkages applyLinkages(String id, String execution, LinkageApplication request) {
        Application application = request.application();
        var proof = new Proof(id, execution, application.contextVersion(), application.draftVersion());
        return conversations.withVisualizationApplication(proof, application.action(), application.canvasType(), application.resourceId(),
                application.plan(), validated -> linkages.apply(application, validated, request.expectedContentId()));
    }

    @jakarta.annotation.Resource
    private VisualizationOuterParamEdits outer;

    @Override public OuterParamResult outerParameters(String id, String execution, OuterParamApplication request) {
        var application = request.application();
        var proof = new Proof(id,execution,application.contextVersion(),application.draftVersion());
        return conversations.withVisualizationApplication(proof,application.action(),application.canvasType(),application.resourceId(),
                application.plan(),verified -> outer.execute(application,verified,request.expectedContentId(),request.commit()));
    }

    @jakarta.annotation.Resource
    private io.dataease.ai.scene.visualization.VisualizationJumpEdits jumps;

    @Override public JumpResult jumps(String id, String execution, JumpApplication request) {
        var application = request.application();
        var proof = new Proof(id, execution, application.contextVersion(), application.draftVersion());
        return conversations.withVisualizationApplication(proof, application.action(), application.canvasType(), application.resourceId(),
                application.plan(), verified -> jumps.execute(request, verified, request.commit()));
    }
}
