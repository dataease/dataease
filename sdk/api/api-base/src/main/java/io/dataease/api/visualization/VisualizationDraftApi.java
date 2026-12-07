package io.dataease.api.visualization;

import io.dataease.api.visualization.request.VisualizationDraftRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

public interface VisualizationDraftApi {
    @PostMapping("/create")
    String create(@Valid @RequestBody VisualizationDraftRequest request) throws Exception;
}
