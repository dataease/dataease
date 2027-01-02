package io.dataease.api.ai.conversation;

import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RequestMapping("/ai/conversations")
public interface AiVisualizationApi {
    @GetMapping("/visualization-catalog")
    List<Dataset> catalog(@RequestParam String action, @RequestParam String canvasType, @RequestParam String resourceId,
                          @RequestParam(required = false) String afterId);

    @GetMapping("/visualization-directory")
    DatasetPage directory(@RequestParam String action, @RequestParam String canvasType, @RequestParam String resourceId,
                          @RequestParam(required = false) String afterId);

    @PostMapping("/visualization-reference")
    TemplateScene reference(@Valid @RequestBody TemplateRequest request);

    @PostMapping("/visualization-template")
    AiVisualizationTemplate template(@Valid @RequestBody TemplateRequest request);

    @PostMapping("/visualization-ornaments")
    List<String> ornaments(@Valid @RequestBody OrnamentRequest request);

    @PostMapping("/visualization-dataset-fields")
    List<Dataset> datasetFields(@Valid @RequestBody DatasetFieldsRequest request);

    @PostMapping("/{id}/executions/{execution}/visualization-review")
    ReviewAccess review(@PathVariable String id, @PathVariable String execution, @Valid @RequestBody ReviewRequest request);

    @PostMapping("/{id}/executions/{execution}/visualization-application")
    Plan validate(@PathVariable String id, @PathVariable String execution, @Valid @RequestBody Application request);

    @PostMapping("/{id}/executions/{execution}/visualization-linkage-application")
    AppliedLinkages applyLinkages(@PathVariable String id, @PathVariable String execution,
                                 @Valid @RequestBody LinkageApplication request);

    @PostMapping("/{id}/executions/{execution}/visualization-outer-parameters")
    OuterParamResult outerParameters(@PathVariable String id,@PathVariable String execution,@Valid @RequestBody OuterParamApplication request);

    @PostMapping("/{id}/executions/{execution}/visualization-jumps")
    JumpResult jumps(@PathVariable String id, @PathVariable String execution, @Valid @RequestBody JumpApplication request);
}
