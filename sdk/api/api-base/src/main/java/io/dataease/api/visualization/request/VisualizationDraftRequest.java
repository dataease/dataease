package io.dataease.api.visualization.request;

import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Proof;
import io.dataease.extensions.view.dto.ChartViewDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.UUID;

public record VisualizationDraftRequest(@NotNull UUID requestId, @NotNull @Valid Proof proof,
                                        @NotNull Plan plan, @NotNull @Valid Canvas canvas,
                                        @NotNull @Size(max = 121) Map<String, String> componentIds) {
    /** Only the fields needed to create a native, unpublished leaf. */
    public record Canvas(@NotBlank @Size(max = 64) String name, @NotNull Long pid,
                         @NotBlank String busiFlag, @NotBlank @Size(max = 2_000_000) String componentData,
                         @NotBlank @Size(max = 250_000) String canvasStyleData,
                         @NotNull @Size(max = 100) Map<Long, ChartViewDTO> canvasViewInfo) {
    }
}
