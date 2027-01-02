package io.dataease.api.ai.conversation;

import io.dataease.api.material.vo.MaterialBundle;

import java.util.List;
import java.util.Map;

/**
 * Read-only editor input. Kept outside the model, conversation history and application proof.
 * Contains the native design, never the example rows, dataset bindings or application payload.
 */
public record AiVisualizationTemplate(String canvasStyleData, String componentData,
                                      Integer version, String type, Map<String, Plot> plots,
                                      MaterialBundle materialBundle, String materialSourceTemplateId,
                                      int omittedImages) {
    public AiVisualizationTemplate(String canvasStyleData, String componentData, Integer version, String type,
                                   Map<String, Plot> plots, MaterialBundle materialBundle, String materialSourceTemplateId) {
        this(canvasStyleData, componentData, version, type, plots, materialBundle, materialSourceTemplateId, 0);
    }

    /** Axis position, role and presentation hints only. Source field identifiers never cross the API. */
    public record FieldStyle(Integer deType, String groupType, String dateStyle, String summary, String sort,
                             String chartType) {}

    public record Plot(String type, int dimensions, int measures, String attributes, String style,
                       Map<String, Integer> axisCounts, Map<String, List<FieldStyle>> fieldStyles) {
        public Plot(String type, int dimensions, int measures, String attributes, String style) {
            this(type, dimensions, measures, attributes, style, Map.of(), Map.of());
        }

        @Override public String toString() { return "Plot[" + type + "]"; }
    }

    @Override public String toString() { return "AiVisualizationTemplate[" + type + "]"; }
}
