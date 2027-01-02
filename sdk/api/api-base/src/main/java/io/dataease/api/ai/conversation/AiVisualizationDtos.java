package io.dataease.api.ai.conversation;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

/** Author-facing projections. Native canvas JSON and model credentials do not cross this contract. */
public final class AiVisualizationDtos {
    private AiVisualizationDtos() { }

    /** Editor-only resource scope; group 1 is the native destination folder, including root 0. */
    public static final String UNSAVED_CANVAS = "new:(0|[1-9][0-9]{0,18}):[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}";

    public record Field(String id, String name, int deType, String groupType, String dataeaseName,
                        String type, Integer extField, Integer deExtractType, Integer precision,
                        Integer scale, String dateFormat, String description, String semantic, boolean agg, Boolean percentPoints,
                        @JsonIgnore boolean parameterized) {
        public Field(String id, String name, int deType, String groupType, String dataeaseName,
                     String type, Integer extField, Integer deExtractType, Integer precision,
                     Integer scale, String dateFormat, String description, String semantic, boolean agg, Boolean percentPoints) {
            this(id, name, deType, groupType, dataeaseName, type, extField, deExtractType, precision, scale,
                    dateFormat, description, semantic, agg, percentPoints, false);
        }
        public Field(String id, String name, int deType, String groupType, String dataeaseName,
                     String type, Integer extField, Integer deExtractType, Integer precision,
                     Integer scale, String dateFormat, String description, String semantic, boolean agg) {
            this(id, name, deType, groupType, dataeaseName, type, extField, deExtractType, precision, scale,
                    dateFormat, description, semantic, agg, null);
        }
    }
    public record Dataset(String id, String name, List<Field> fields) { }
    /** Server observations at generation time. Never part of the editable plan or a subsequent model transcript. */
    public record CreationAnalysis(List<SourceAnalysis> sources, int queries, long elapsedMillis, int skipped,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) Boolean reused,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) PageGoal goal,
                                   @JsonInclude(JsonInclude.Include.NON_EMPTY) List<SourceCoverage> coverage) {
        public CreationAnalysis(List<SourceAnalysis> sources, int queries, long elapsedMillis, int skipped, Boolean reused, PageGoal goal) {
            this(sources, queries, elapsedMillis, skipped, reused, goal, null);
        }
        public CreationAnalysis(List<SourceAnalysis> sources, int queries, long elapsedMillis, int skipped, Boolean reused) {
            this(sources, queries, elapsedMillis, skipped, reused, null);
        }
        public CreationAnalysis(List<SourceAnalysis> sources, int queries, long elapsedMillis, int skipped) {
            this(sources, queries, elapsedMillis, skipped, null);
        }
    }
    public record SourceCoverage(String dataset, String status, boolean charted, int scopes, int verified) { }
    public record SourceAnalysis(String dataset, List<ObservedFilter> filters, String rows, List<ProfileField> fields,
                                 List<ObservedMetric> metrics, String timeField, String earliest, String latest,
                                 PeriodChange change, List<ObservedGroup> leaders, List<String> limitations) { }
    public record ObservedFilter(String name, String operator, List<String> values) { }
    public record ObservedGroup(String dimension, String member, String metric, String value, String unit,
                                String share, boolean tied) { }
    public record ProfileField(String name, String missing, String distinctValues) { }
    /** Numeric strings retain the precision of the native aggregate, including large counts. */
    public record ObservedMetric(String name, String aggregation, String value, String unit) { }
    public record PeriodChange(String metric, String unit, String from, String to, String before, String after,
                               String difference, String percent, List<GroupChange> contributions) { }
    public record GroupChange(String dimension, String member, String before, String after, String difference,
                              String share) { }

    public record DatasetEntry(String id, String name) { }
    public record DatasetPage(List<DatasetEntry> items, String nextAfterId) { }
    public record DatasetFieldsRequest(@NotBlank String action, @NotBlank String canvasType,
                                       @NotBlank @Size(max = 128) String resourceId,
                                       @NotNull @Size(min = 1, max = 128) List<@NotBlank @Size(max = 19) String> datasetIds) { }
    public record Dimension(String fieldId, String dateStyle,
                            @JsonInclude(JsonInclude.Include.NON_NULL) String sort) {
        public Dimension(String fieldId, String dateStyle) { this(fieldId, dateStyle, null); }
    }
    public record Metric(String fieldId, String aggregation, String unit, Boolean percentPoints,
                         @JsonInclude(JsonInclude.Include.NON_NULL) String sort) {
        public Metric(String fieldId, String aggregation, String unit, Boolean percentPoints) {
            this(fieldId, aggregation, unit, percentPoints, null);
        }
        public Metric(String fieldId, String aggregation, String unit) { this(fieldId, aggregation, unit, null); }
    }
    public record Filter(String fieldId, String operator, List<String> values,
                         @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> latestCompleteYear) {
        public Filter(String fieldId, String operator, List<String> values) {
            this(fieldId, operator, values, null);
        }
        /** A native dynamic date is resolved at query time, including after a saved page is reopened. */
        @JsonIgnore
        public String periodGranularity() {
            if (!"period".equals(operator) || values == null || values.size() != 1 || values.getFirst() == null) return null;
            return switch (values.getFirst()) {
                case "thisYear", "lastYear" -> "year";
                case "thisMonth", "lastMonth" -> "month";
                case "today", "yesterday" -> "date";
                default -> null;
            };
        }
    }
    public record CreationFrame(int widthPx, int heightPx, @JsonInclude(JsonInclude.Include.NON_NULL) Integer gridColumns) { }
    public record CreationOverlay(String host, String corner) { }
    public record CreationSlot(int row, int weight, @JsonInclude(JsonInclude.Include.NON_NULL) Boolean focus,
                               @JsonInclude(JsonInclude.Include.NON_NULL) CreationOverlay overlay,
                               @JsonInclude(JsonInclude.Include.NON_NULL) String anchor,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Boolean fixedRow) {
        public CreationSlot(int row, int weight, Boolean focus, CreationOverlay overlay) {
            this(row, weight, focus, overlay, null, null);
        }
        public CreationSlot(int row, int weight) {
            this(row, weight, null, null);
        }
    }
    public record Chart(String key, String title, String type, String datasetId, List<Dimension> dimensions,
                        List<Metric> metrics, List<Filter> filters, String basis, List<String> questions,
                        @JsonInclude(JsonInclude.Include.NON_NULL) CreationSlot slot,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Integer limit) {
        public Chart(String key, String title, String type, String datasetId, List<Dimension> dimensions,
                     List<Metric> metrics, List<Filter> filters, String basis, List<String> questions, CreationSlot slot) {
            this(key, title, type, datasetId, dimensions, metrics, filters, basis, questions, slot, null);
        }
        public Chart(String key, String title, String type, String datasetId, List<Dimension> dimensions,
                     List<Metric> metrics, List<Filter> filters, String basis, List<String> questions) {
            this(key, title, type, datasetId, dimensions, metrics, filters, basis, questions, null);
        }
    }
    public record Query(String key, String title, String datasetId, String fieldId, String control,
                        List<String> targets, List<String> defaults,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Integer row) {
        public Query(String key, String title, String datasetId, String fieldId, String control,
                     List<String> targets, List<String> defaults) {
            this(key, title, datasetId, fieldId, control, targets, defaults, null);
        }
    }
    public record GridItem(String id, int x, int y, int sizeX, int sizeY, boolean movable, boolean indicator) { }
    public record DashboardGrid(int columns, List<GridItem> items) { }
    public record DashboardPlacement(String id, int x, int y, int sizeX, int sizeY) { }
    public record NativeEdit(double width, double height, Map<String, Object> canvas, List<NativeItem> items,
                             Map<String, Object> resource) {
        public NativeEdit(double width, double height, Map<String, Object> canvas, List<NativeItem> items) {
            this(width, height, canvas, items, null);
        }
    }
    public record NativeItem(String id, String kind, String chartType, Map<String, Object> values,
                             Map<String, Object> view, Map<String, String> series, Boolean colorThreshold) {
        public NativeItem(String id, String kind, String chartType, Map<String, Object> values,
                          Map<String, Object> view, Map<String, String> series) {
            this(id, kind, chartType, values, view, series, null);
        }
    }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record NativeChange(String op, String scope, String id, Map<String, Object> values, String relativeTo, String place,
                               Map<String, String> bindingMap) {
        public NativeChange(String op, String scope, String id, Map<String, Object> values, String relativeTo, String place) {
            this(op, scope, id, values, relativeTo, place, null);
        }
    }
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record NativeRead(String scope, String id, String section) { }

    public record ChartSelection(@NotNull @Valid Proof proof, @NotBlank String datasetId, @NotBlank String type,
                                 @NotNull @Size(max = 16) List<@NotNull @Valid Dimension> dimensions,
                                 @NotNull @Size(max = 16) List<@NotNull @Valid Metric> metrics) { }

    public record FilterChoice(String label, String datasetId, String fieldId, List<String> targetIds) { }
    public record FilterField(@NotBlank String datasetId, @NotBlank String fieldId) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record FilterSelection(@NotNull @Valid Proof proof, String datasetId, String fieldId,
                                  @Size(min = 1, max = 64) List<@NotNull @Valid FilterField> fields,
                                  @Size(max = 100) String componentId,
                                  @Size(min = 1, max = 64) List<Map<String, Object>> conditions) {
        public FilterSelection(Proof proof, String datasetId, String fieldId, List<FilterField> fields) {
            this(proof, datasetId, fieldId, fields, null, null);
        }
        public FilterSelection(Proof proof, String datasetId, String fieldId) {
            this(proof, datasetId, fieldId, null);
        }
        public FilterSelection(Proof proof, List<FilterField> fields) {
            this(proof, null, null, fields);
        }
    }

    /** Model intents are compiled into a bounded sequence. Steps never contain executable text or credentials. */
    public record TaskStep(String kind, @Size(max = 8) List<String> dependsOn) { }
    public record TaskPlan(@Size(max = 12) List<String> operations, @Size(max = 10) List<TaskStep> steps,
                           int maxExecutions) { }
    /** A model-selected editor workflow. Layer aliases only identify entries in this request. */
    public record Route(String action, String layer, String delivery,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 256) String layerName,
                        @JsonInclude(JsonInclude.Include.NON_NULL) String placementIntent,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean rearrange,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean review,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 128) List<String> moveOnly,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 20) String specialist,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 100) String chartId,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Valid TaskPlan taskPlan,
                        @JsonInclude(JsonInclude.Include.NON_NULL) Boolean appendOnly,
                        @JsonInclude(JsonInclude.Include.NON_NULL) @Size(max = 256) String templateQuote,
                        @JsonInclude(JsonInclude.Include.NON_EMPTY) @Size(max = 16) List<String> inspectionIds) {
        public Route(String action, String layer, String delivery, String layerName, String placementIntent,
                     Boolean rearrange, Boolean review, List<String> moveOnly, String specialist, String chartId,
                     TaskPlan taskPlan, Boolean appendOnly, String templateQuote) {
            this(action, layer, delivery, layerName, placementIntent, rearrange, review, moveOnly, specialist, chartId,
                    taskPlan, appendOnly, templateQuote, null);
        }

        public Route(String action, String layer, String delivery, String layerName, String placementIntent,
                     Boolean rearrange, Boolean review, List<String> moveOnly, String specialist, String chartId,
                     TaskPlan taskPlan, Boolean appendOnly) {
            this(action, layer, delivery, layerName, placementIntent, rearrange, review, moveOnly, specialist, chartId,
                    taskPlan, appendOnly, null);
        }

        public Route(String action, String layer, String delivery, String layerName, String placementIntent,
                     Boolean rearrange, Boolean review, List<String> moveOnly, String specialist, String chartId,
                     TaskPlan taskPlan) {
            this(action, layer, delivery, layerName, placementIntent, rearrange, review, moveOnly, specialist, chartId,
                    taskPlan, null);
        }
        public Route(String action, String layer, String delivery, String layerName, String placementIntent,
                     Boolean rearrange, Boolean review, List<String> moveOnly, String specialist, String chartId) {
            this(action, layer, delivery, layerName, placementIntent, rearrange, review, moveOnly, specialist, chartId, null);
        }
        public Route(String action, String layer, String delivery, String layerName, String placementIntent,
                     Boolean rearrange, Boolean review, List<String> moveOnly, String specialist) {
            this(action, layer, delivery, layerName, placementIntent, rearrange, review, moveOnly, specialist, null);
        }
        public Route(String action, String layer, String delivery, String layerName, String placementIntent,
                     Boolean rearrange, Boolean review, List<String> moveOnly) {
            this(action, layer, delivery, layerName, placementIntent, rearrange, review, moveOnly, null);
        }
        public Route(String action, String layer, String delivery, String layerName, String placementIntent) {
            this(action, layer, delivery, layerName, placementIntent, null, null, null);
        }
        public Route(String action, String layer, String delivery, String layerName) {
            this(action, layer, delivery, layerName, null);
        }
        public Route(String action, String layer, String delivery) {
            this(action, layer, delivery, null);
        }
    }
    public record RouteItem(String id, Boolean selected) { }
    public record RouteLayer(String key, String name, List<RouteItem> components) { }
    public record RouteContext(String activeLayer, String preferredAction, String previousLayer, List<RouteLayer> layers) { }

    /** Editorial advice. A proposed title is signed with the verified component ID and reviewed before application. */
    public record ReadingSuggestion(String componentId, String reason, String impact, String action,
                                    @JsonInclude(JsonInclude.Include.NON_NULL) String basis,
                                    @JsonInclude(JsonInclude.Include.NON_NULL) String suggestedTitle) {
        public ReadingSuggestion(String componentId, String reason, String impact, String action, String basis) {
            this(componentId, reason, impact, action, basis, null);
        }
        public ReadingSuggestion(String componentId, String reason, String impact, String action) {
            this(componentId, reason, impact, action, null);
        }
    }
    /** Bounded editor rule observations. These inputs are not publication or authorization decisions. */
    public record CheckFinding(String componentId, String kind, String reason, Number size,
                               @JsonInclude(JsonInclude.Include.NON_NULL) PeerComparison peer) {
        public CheckFinding(String componentId, String kind, String reason, Number size) {
            this(componentId, kind, reason, size, null);
        }
    }
    public record PeerComparison(List<String> references, String property, String before, String after,
                                 @JsonInclude(JsonInclude.Include.NON_NULL) Boolean fontSize) {
        public PeerComparison(List<String> references, String property, String before, String after) {
            this(references, property, before, after, null);
        }
    }

    /** Zero-based rectangles in a single layer, in dashboard cells or screen pixels. */
    public record CheckRect(String id, double x, double y, double w, double h) { }
    public record CheckLayer(double width, double height, List<CheckRect> items, @JsonInclude(JsonInclude.Include.NON_NULL) String unit,
                             @JsonInclude(JsonInclude.Include.NON_NULL) List<String> writableIds,
                             @JsonInclude(JsonInclude.Include.NON_NULL) Integer viewportRows) {
        public CheckLayer(double width, double height, List<CheckRect> items, String unit) {
            this(width, height, items, unit, null, null);
        }
        public CheckLayer(double width, double height, List<CheckRect> items) { this(width, height, items, null); }
    }
    public record LayoutCandidate(String id, String kind, List<String> references, List<CheckRect> placements) { }
    /** Measurements in preview pixels. Unknown metrics are absent. No text, chart data or images. */
    public record RenderBox(String id, int x, int y, int width, int height, Map<String, Integer> metrics) { }
    public record RenderSize(int width, int height) { }
    public record RenderOption(String action, List<String> targets,
                               @JsonInclude(JsonInclude.Include.NON_NULL) List<RenderSize> after) {
        public RenderOption(String action, List<String> targets) { this(action, targets, null); }
    }
    /** Coordinates are zero-based dashboard cells or design pixels. Style keys come from the native presentation catalog. */
    public record DesignItem(String id, List<Integer> rect, boolean fixed, Map<String, Object> style,
                             @JsonInclude(JsonInclude.Include.NON_NULL) String anchor,
                             @JsonInclude(JsonInclude.Include.NON_NULL) List<String> members) {
        public DesignItem(String id, List<Integer> rect, boolean fixed, Map<String, Object> style, String anchor) {
            this(id, rect, fixed, style, anchor, null);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DesignReview(int round, int width, int height, List<DesignItem> items, Map<String, Object> canvas,
                               String beforeId, String feedback, List<String> affected, String priorChoice, String control,
                               DesignAttempt attempted, List<DesignDifference> differences) { }

    public record DesignDifference(String id, String metric, Integer before, Integer after) { }

    public record DesignAttempt(List<DesignEdit> edits, Map<String, Object> canvas) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DesignEdit(String id, List<Integer> rect, Map<String, Object> style) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DesignRevision(String reason, String componentId, String control) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DesignDecision(String choice, boolean satisfied, String focus, List<DesignEdit> edits,
                                 Map<String, Object> canvas, DesignRevision revision) {
        public DesignDecision(String choice, boolean satisfied, String focus, List<DesignEdit> edits, Map<String, Object> canvas) {
            this(choice, satisfied, focus, edits, canvas, null);
        }
    }

    public record RenderReview(List<RenderBox> boxes, List<RenderOption> options,
                               @JsonInclude(JsonInclude.Include.NON_NULL) String previewId,
                               @JsonInclude(JsonInclude.Include.NON_NULL) DesignReview designer,
                               @JsonInclude(JsonInclude.Include.NON_NULL) String referenceId) {
        public RenderReview(List<RenderBox> boxes, List<RenderOption> options, String previewId, DesignReview designer) {
            this(boxes, options, previewId, designer, null);
        }
        public RenderReview(List<RenderBox> boxes, List<RenderOption> options, String previewId) {
            this(boxes, options, previewId, null);
        }
        public RenderReview(List<RenderBox> boxes, List<RenderOption> options) { this(boxes, options, null); }
    }

    /** Optional crop of a measured component, under the original screenshot grant only. */
    public record ReviewDetail(int width, int height,
                               @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
                               @NotNull @Size(max = 786432) byte[] pixels) {
        @Override public String toString() { return "ReviewDetail[omitted]"; }
    }

    /** Only bounded RGB565 pixels for a server-authorized canvas capture. No URLs, markup or client-supplied file formats. */
    public record ReviewThumbnail(@NotBlank @Size(max = 36) String ticket, int width, int height,
                                  @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
                                  @NotNull @Size(max = 1920000) byte[] pixels,
                                  @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean original,
                                  @Valid @JsonInclude(JsonInclude.Include.NON_NULL) ReviewDetail detail,
                                  @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean reference) {
        public ReviewThumbnail(String ticket, int width, int height, byte[] pixels, boolean original, ReviewDetail detail) {
            this(ticket, width, height, pixels, original, detail, false);
        }
        public ReviewThumbnail(String ticket, int width, int height, byte[] pixels, boolean original) {
            this(ticket, width, height, pixels, original, null);
        }
        public ReviewThumbnail(String ticket, int width, int height, byte[] pixels) {
            this(ticket, width, height, pixels, false);
        }

        @Override public String toString() { return "ReviewThumbnail[omitted]"; }
    }
    public record ReviewRequest(@NotBlank @Size(max = 100) String contextVersion,
                                @NotBlank @Size(max = 100) String draftVersion,
                                @Valid ReviewThumbnail thumbnail) { }
    public record ReviewAccess(String status, String ticket, String previewId, String executionId,
                               AiConversationDtos.Metering metering, @JsonInclude(JsonInclude.Include.NON_DEFAULT) boolean original) {
        public ReviewAccess(String status, String ticket, String previewId, String executionId, AiConversationDtos.Metering metering) {
            this(status, ticket, previewId, executionId, metering, false);
        }

        public static ReviewAccess textOnly() { return new ReviewAccess("DISABLED", null, null, null, null); }
    }
    public record CheckLayout(List<CheckLayer> layers, List<LayoutCandidate> candidates,
                              @JsonInclude(JsonInclude.Include.NON_NULL) Boolean modelFirst,
                              @JsonInclude(JsonInclude.Include.NON_NULL) RenderReview render) {
        public CheckLayout(List<CheckLayer> layers, List<LayoutCandidate> candidates, Boolean modelFirst) {
            this(layers, candidates, modelFirst, null);
        }
        public CheckLayout(List<CheckLayer> layers, List<LayoutCandidate> candidates) { this(layers, candidates, null); }
    }
    public record LayoutSuggestion(String candidateId, String reason, String impact,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) List<String> references,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) List<CheckRect> placements) {
        public LayoutSuggestion(String candidateId, String reason, String impact) {
            this(candidateId, reason, impact, null, null);
        }
    }

    public record StylePeerGroup(List<String> members, String reason) { }
    public record ImageFinding(String componentId, String issue) { }

    public record DataPreparation(String kind, @JsonInclude(JsonInclude.Include.NON_NULL) String datasetId, String purpose) { }

    /** The editor receives native asset references only after the server has resolved a local alias. */
    public record DesignAsset(String materialName, String reference) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PageEffects(String block, String icon, String motion, String metrics, DesignAsset backdrop,
                              Illustration backdropOffer) {
        public PageEffects(String block, String icon, String motion, String metrics, DesignAsset backdrop) {
            this(block, icon, motion, metrics, backdrop, null);
        }
    }

    /** Relative bands and metric positions, never markup, data values or resource IDs. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ScreenValue(int index, Integer change, Integer detail, String label, String code, Integer digits) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ScreenRank(int top, String accent) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ScreenPanel(String kind, String key, String plot, String tag, String note, int weight,
                              List<ScreenValue> values, ScreenRank rank, String artTitle, Boolean linkedLegend) {
        public ScreenPanel(String kind, String key, String plot, String tag, String note, int weight,
                           List<ScreenValue> values, ScreenRank rank, String artTitle) {
            this(kind, key, plot, tag, note, weight, values, rank, artTitle, null);
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ScreenReport(String badge, String kicker, String period, String source,
                               List<List<ScreenPanel>> rows) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PageDesign(int version, String pattern, String composition, int intensity, String accent,
                             String caption, Map<String, String> marks, DesignAsset asset, String palettePattern,
                             @JsonInclude(JsonInclude.Include.NON_EMPTY) Map<String, DesignAsset> cardImages,
                             PageEffects effects, ScreenReport report) {
        public PageDesign(int version, String pattern, String composition, int intensity, String accent,
                          String caption, Map<String, String> marks, DesignAsset asset, String palettePattern,
                          Map<String, DesignAsset> cardImages, PageEffects effects) {
            this(version, pattern, composition, intensity, accent, caption, marks, asset, palettePattern,
                    cardImages, effects, null);
        }

        public PageDesign(int version, String pattern, String composition, int intensity, String accent,
                          String caption, Map<String, String> marks, DesignAsset asset, String palettePattern,
                          Map<String, DesignAsset> cardImages) {
            this(version, pattern, composition, intensity, accent, caption, marks, asset, palettePattern, cardImages, null);
        }

        public PageDesign withEffects(PageEffects value) {
            return new PageDesign(version, pattern, composition, intensity, accent, caption, marks, asset,
                    palettePattern, cardImages, value, report);
        }

        public PageDesign {
            cardImages = cardImages == null ? Map.of() : Map.copyOf(cardImages);
        }

        public PageDesign(int version, String pattern, String composition, int intensity, String accent,
                          String caption, Map<String, String> marks, DesignAsset asset, String palettePattern) {
            this(version, pattern, composition, intensity, accent, caption, marks, asset, palettePattern, Map.of());
        }

        // Changing a header illustration does not implicitly recolor the entire page.
        public String paletteKey() {
            return palettePattern == null ? pattern : palettePattern;
        }
    }

    /** Only public source metadata and editable region names, never the stored drawing recipe. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ArtDetails(String source, String license, String creator, List<String> palette, List<String> regions) { }

    /** The first asset is the default. The other candidates are ordinary authorized material references. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Illustration(String placement, String targetId, String scene, boolean dark,
                               boolean generated, List<DesignAsset> choices, Integer choice,
                               Map<String, ArtDetails> details) {
        public Illustration {
            choices = List.copyOf(choices);
            details = details == null || details.isEmpty() ? null : Map.copyOf(details);
        }
        public Illustration(String placement, String targetId, String scene, boolean dark,
                            boolean generated, List<DesignAsset> choices, Integer choice) {
            this(placement, targetId, scene, dark, generated, choices, choice, null);
        }
        public Illustration(String placement, String targetId, String scene, boolean dark,
                            boolean generated, List<DesignAsset> choices) {
            this(placement, targetId, scene, dark, generated, choices, null);
        }
    }

    /** Opt-in artistic hints only. Palette-only input never carries a reference image. */
    public record ArtPreference(@Size(max = 24) String pattern, @Size(max = 24) String composition,
                                @Size(max = 24) String block, @Size(max = 24) String icon,
                                @Size(max = 24) String metrics, @Size(max = 24) String scene,
                                Integer intensity, @Size(max = 5) List<String> palette) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record IllustrationRequest(boolean regenerate, @Size(max = 16) String placement,
                                      @Size(max = 24) String scene, @Size(max = 16) String region,
                                      @Valid ArtPreference preference, @Size(max = 5) List<String> referenceColors,
                                      @JsonInclude(JsonInclude.Include.NON_EMPTY) @Size(max = 5) List<String> canvasColors) {
        public IllustrationRequest(boolean regenerate, String placement, String scene, String region,
                                   ArtPreference preference, List<String> referenceColors) {
            this(regenerate, placement, scene, region, preference, referenceColors, null);
        }
        public IllustrationRequest(boolean regenerate, String placement, String scene) {
            this(regenerate, placement, scene, null, null, null);
        }
    }

    public record TemplateRequest(@NotBlank @Size(max = 12) String canvasType, @NotBlank @Size(max = 100) String resourceId,
                                  @NotBlank @Size(max = 8) String source, @NotBlank @Size(max = 96) String id,
                                  boolean artwork) { }

    /** Positions are thousandths of the design surface. No sample titles, field identifiers or expressions. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ReferenceBox(String role, String type, int x, int y, int w, int h, String color, Integer size) { }

    /** Preview bytes never enter a persisted plan or template import. */
    public record TemplateScene(String preview) {
        @Override public String toString() { return "TemplateScene[omitted]"; }
    }

    /** No URLs, paths, XML, user text or arbitrary drawing commands. */
    public record Ornament(@NotBlank @Size(max = 16) String layer, @NotBlank @Size(max = 16) String motif,
                           int aspect, @NotNull @Size(min = 3, max = 3) List<@NotBlank @Size(max = 7) String> colors) { }

    public record OrnamentRequest(@NotBlank @Size(max = 12) String canvasType, @NotBlank @Size(max = 100) String resourceId,
                                  @NotNull @Size(min = 1, max = 28) List<@NotNull @Valid Ornament> ornaments) { }

    public record ReferenceDesign(String source, String mode, @Size(max = 4) List<String> features,
                                  @Valid @Size(max = 40) List<ReferenceBox> regions,
                                  @JsonInclude(JsonInclude.Include.NON_NULL) Boolean nativeLayout) {
        public ReferenceDesign(String source, String mode, List<String> features, List<ReferenceBox> regions) {
            this(source, mode, features, regions, null);
        }
    }

    /** Reusable visual structure only. No image, sample, reference text or field binding. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DesignProfile(String theme, String density, String focus, String heading, String surface,
                                String decoration, List<Integer> bands, List<Integer> widths, List<String> palette) { }

    /** A model's suggested reading order is descriptive, never evidence for a fixed filter or metric. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PageGoal(String subject, String audience, List<String> chapters, String emphasis,
                           String designCase, String artwork) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    /** Presentation-only aliases for components that already passed the data checks. */
    public record SectionBrief(@NotNull @Size(min = 1, max = 40) List<@NotBlank @Size(max = 240) String> regions,
                               @NotNull @Size(min = 1, max = 40) List<@NotBlank @Size(max = 164) String> charts) { }

    public record Section(String title, List<Integer> charts) { }

    /** Spatial preference over verified aliases. The caller checks the quotation against the current turn. */
    public record RegionAnchor(int chart, int region, String quote) { }

    public record CreativeContext(String designCase, @Valid DesignProfile style, String topic, String emphasis,
                                  String supplement, List<String> excluded, String previewId, @Valid PageGoal goal,
                                  Boolean automatic, @Valid @Size(max = 5) List<FilterField> recommendedFields,
                                  @Valid ReferenceDesign reference, @Size(max = 160) List<String> templates,
                                  @JsonInclude(JsonInclude.Include.NON_NULL) @Valid SectionBrief grouping) {
        public CreativeContext(String designCase, DesignProfile style, String topic, String emphasis, String supplement,
                               List<String> excluded, String previewId, PageGoal goal, Boolean automatic, List<FilterField> recommendedFields,
                               ReferenceDesign reference, List<String> templates) {
            this(designCase, style, topic, emphasis, supplement, excluded, previewId, goal, automatic, recommendedFields,
                    reference, templates, null);
        }
        public CreativeContext(String designCase, DesignProfile style, String topic, String emphasis, String supplement,
                               List<String> excluded, String previewId, PageGoal goal, Boolean automatic, List<FilterField> recommendedFields) {
            this(designCase, style, topic, emphasis, supplement, excluded, previewId, goal, automatic, recommendedFields, null, null);
        }
        public CreativeContext(String designCase, DesignProfile style, String topic, String emphasis, String supplement,
                               List<String> excluded, String previewId, PageGoal goal, Boolean automatic) {
            this(designCase, style, topic, emphasis, supplement, excluded, previewId, goal, automatic, null);
        }
    }

    public record PageDirection(String title, String focus, String designCase, List<String> fields,
                                @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FilterField> recommendedFields) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record PageGuidance(List<PageDirection> directions, String expansion, DesignProfile style,
                               List<ReferenceBox> regions, List<Integer> choices, List<Section> sections,
                               @JsonInclude(JsonInclude.Include.NON_NULL) List<RegionAnchor> anchors,
                               @JsonInclude(JsonInclude.Include.NON_NULL) List<String> captions) {
        public PageGuidance(List<PageDirection> directions, String expansion, DesignProfile style,
                            List<ReferenceBox> regions, List<Integer> choices, List<Section> sections) {
            this(directions, expansion, style, regions, choices, sections, null, null);
        }

        public PageGuidance(List<PageDirection> directions, String expansion, DesignProfile style,
                            List<ReferenceBox> regions, List<Integer> choices) {
            this(directions, expansion, style, regions, choices, null);
        }
        public PageGuidance(List<PageDirection> directions, String expansion, DesignProfile style) {
            this(directions, expansion, style, null, null);
        }
    }

    public record Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                       List<String> questions, List<String> advice, Integer fontSize,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<DashboardPlacement> placements,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<NativeChange> changes,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<NativeRead> contextReads,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) List<FilterChoice> filterChoices,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<String> deletionMovableIds,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Route route,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<ReadingSuggestion> readingSuggestions,
                       @JsonInclude(JsonInclude.Include.NON_NULL) String checkFocus,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) List<LayoutSuggestion> layoutSuggestions,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> verifiedGridCandidateIds,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) List<String> verifiedLayoutComponentIds,
                       @JsonInclude(JsonInclude.Include.NON_EMPTY) List<StylePeerGroup> stylePeerGroups,
                       @JsonInclude(JsonInclude.Include.NON_NULL) DataPreparation dataPreparation,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<String> visualRepairs,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<ImageFinding> imageFindings,
                       @JsonInclude(JsonInclude.Include.NON_NULL) PageDesign design,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Illustration illustration,
                       @JsonInclude(JsonInclude.Include.NON_NULL) DesignDecision visualDecision,
                       @JsonInclude(JsonInclude.Include.NON_NULL) PageGuidance guidance) {
        public static Plan guidance(PageGuidance guidance) {
            return new Plan("", "keep", "keep", List.of(), List.of(), List.of(), List.of(), null, null,
                    null, null, null, null, null, null, null, null, null, null, null, null, null, null, null,
                    null, null, guidance);
        }

        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups, DataPreparation dataPreparation, List<String> visualRepairs,
                    List<ImageFinding> imageFindings, PageDesign design, Illustration illustration, DesignDecision visualDecision) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs, imageFindings, design,
                    illustration, visualDecision, null);
        }

        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups, DataPreparation dataPreparation, List<String> visualRepairs,
                    List<ImageFinding> imageFindings, PageDesign design, Illustration illustration) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs, imageFindings, design, illustration, null);
        }

        /** Whole-page turns can offer a second independent set of choices for the canvas. */
        public Illustration illustrationFor(Boolean backdrop) {
            if (!Boolean.TRUE.equals(backdrop)) return illustration;
            return design == null || design.effects() == null ? null : design.effects().backdropOffer();
        }

        public Plan withIllustration(Illustration value) {
            return new Plan(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions,
                    verifiedGridCandidateIds, verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs,
                    imageFindings, design, value, visualDecision);
        }

        public Plan withCharts(List<Chart> value) {
            return withContent(value, queries);
        }

        public Plan withContent(List<Chart> value, List<Query> controls) {
            return new Plan(name, layout, theme, value, controls, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions,
                    verifiedGridCandidateIds, verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs,
                    imageFindings, design, illustration, visualDecision);
        }

        public Plan withDesign(PageDesign value) {
            return new Plan(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions,
                    verifiedGridCandidateIds, verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs,
                    imageFindings, value, illustration, visualDecision);
        }

        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups, DataPreparation dataPreparation, List<String> visualRepairs,
                    List<ImageFinding> imageFindings, PageDesign design) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs, imageFindings, design, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups, DataPreparation dataPreparation, List<String> visualRepairs,
                    List<ImageFinding> imageFindings) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs, imageFindings, null, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups, DataPreparation dataPreparation, List<String> visualRepairs) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, visualRepairs, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups, DataPreparation dataPreparation) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, dataPreparation, null);
        }

        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds,
                    List<StylePeerGroup> stylePeerGroups) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds,
                    verifiedLayoutComponentIds, stylePeerGroups, null);
        }

        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds, List<String> verifiedLayoutComponentIds) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads, filterChoices,
                    deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, verifiedGridCandidateIds, verifiedLayoutComponentIds, null);
        }

        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions, List<String> verifiedGridCandidateIds) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions,
                    verifiedGridCandidateIds, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus,
                    List<LayoutSuggestion> layoutSuggestions) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, readingSuggestions, checkFocus, layoutSuggestions, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route, List<ReadingSuggestion> readingSuggestions, String checkFocus) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, readingSuggestions, checkFocus, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds, Route route) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes, contextReads,
                    filterChoices, deletionMovableIds, route, null, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices,
                    List<String> deletionMovableIds) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes,
                    contextReads, filterChoices, deletionMovableIds, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads, List<FilterChoice> filterChoices) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, changes,
                    contextReads, filterChoices, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements,
                    List<NativeChange> changes, List<NativeRead> contextReads) {
            this(name,layout,theme,charts,queries,questions,advice,fontSize,placements,changes,contextReads,null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize, List<DashboardPlacement> placements) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, placements, null, null);
        }
        public Plan(String name, String layout, String theme, List<Chart> charts, List<Query> queries,
                    List<String> questions, List<String> advice, Integer fontSize) {
            this(name, layout, theme, charts, queries, questions, advice, fontSize, null);
        }
    }

    /** Only explicit author-visible labels, field bindings and layout are accepted from the editor. */
    public record Component(String id, String title, String type, String datasetId, Boolean locked,
                            List<String> fieldIds, Integer fontSize,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Map<String,List<BoundField>> axes,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean hasFixedFilters,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean deletable,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Double top,
                            @JsonInclude(JsonInclude.Include.NON_NULL) List<String> removalIds,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean filterTarget,
                            @JsonInclude(JsonInclude.Include.NON_NULL) Boolean titleEditable,
                            @JsonInclude(JsonInclude.Include.NON_EMPTY) @Size(max = 64) List<@Valid FilterField> queryFields) {
        public Component(String id, String title, String type, String datasetId, Boolean locked,
                         List<String> fieldIds, Integer fontSize, Map<String,List<BoundField>> axes, Boolean hasFixedFilters,
                         Boolean deletable, Double top, List<String> removalIds, Boolean filterTarget, Boolean titleEditable) {
            this(id, title, type, datasetId, locked, fieldIds, fontSize, axes, hasFixedFilters, deletable, top,
                    removalIds, filterTarget, titleEditable, null);
        }
        public Component(String id, String title, String type, String datasetId, Boolean locked,
                         List<String> fieldIds, Integer fontSize, Map<String,List<BoundField>> axes, Boolean hasFixedFilters,
                         Boolean deletable, Double top, List<String> removalIds, Boolean filterTarget) {
            this(id, title, type, datasetId, locked, fieldIds, fontSize, axes, hasFixedFilters, deletable, top, removalIds, filterTarget, null);
        }
        public Component(String id, String title, String type, String datasetId, Boolean locked,
                         List<String> fieldIds, Integer fontSize, Map<String,List<BoundField>> axes, Boolean hasFixedFilters,
                         Boolean deletable, Double top, List<String> removalIds) {
            this(id,title,type,datasetId,locked,fieldIds,fontSize,axes,hasFixedFilters,deletable,top,removalIds,null);
        }
        public Component(String id, String title, String type, String datasetId, Boolean locked,
                         List<String> fieldIds, Integer fontSize, Map<String,List<BoundField>> axes, Boolean hasFixedFilters,
                         Boolean deletable, Double top) {
            this(id,title,type,datasetId,locked,fieldIds,fontSize,axes,hasFixedFilters,deletable,top,null);
        }
        public Component(String id, String title, String type, String datasetId, Boolean locked,
                         List<String> fieldIds, Integer fontSize, Map<String,List<BoundField>> axes, Boolean hasFixedFilters) {
            this(id,title,type,datasetId,locked,fieldIds,fontSize,axes,hasFixedFilters,null,null);
        }
        public Component(String id, String title, String type, String datasetId, Boolean locked, List<String> fieldIds, Integer fontSize) {
            this(id,title,type,datasetId,locked,fieldIds,fontSize,null,null);
        }
    }
    public record BoundField(String fieldId, String aggregation, String dateStyle) { }
    /** Author-visible, completed editor turns. Message contents are resolved from server-owned receipts. */
    public record DialogueTurn(Proof proof, String state, List<String> targetIds,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Integer illustrationChoice,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Boolean illustrationBackdrop,
                               @JsonInclude(JsonInclude.Include.NON_NULL) Boolean currentSnapshot) {
        public DialogueTurn(Proof proof, String state, List<String> targetIds, Integer illustrationChoice,
                            Boolean illustrationBackdrop) {
            this(proof, state, targetIds, illustrationChoice, illustrationBackdrop, null);
        }
        public DialogueTurn(Proof proof, String state, List<String> targetIds, Integer illustrationChoice) {
            this(proof, state, targetIds, illustrationChoice, null);
        }

        public DialogueTurn(Proof proof, String state, List<String> targetIds) {
            this(proof, state, targetIds, null);
        }
    }

    /** Optional editor constraints. They cannot grant access to any additional chart or field. */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AxisAlternative(String type, List<Integer> deTypes) { }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record AxisRule(String type, Integer limit, Boolean required, Boolean duplicate,
                           List<Integer> deTypes, Boolean excludeCount, List<String> excludeIds,
                           List<AxisAlternative> alternatives, String sameTypeAs,
                           String limitAxis, Integer limitWhen, List<String> summaries) { }

    /** A native toolbar entry actually offered by the current editor. The server verifies the type independently. */
    public record AddableComponent(String component, String innerType, String label,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) List<String> axes,
                                   @JsonInclude(JsonInclude.Include.NON_NULL) Map<String, AxisRule> axisRules) {
        public AddableComponent(String component, String innerType, String label, List<String> axes) {
            this(component, innerType, label, axes, null);
        }
        public AddableComponent(String component, String innerType, String label) { this(component,innerType,label,null); }
    }

    public record Open(String action, String canvasType, List<String> datasetIds, String targetId,
                       String draftRevision, String layout, String theme, List<Component> components, Plan plan, String purpose,
                       @JsonInclude(JsonInclude.Include.NON_NULL) DashboardGrid dashboardGrid,
                       @JsonInclude(JsonInclude.Include.NON_NULL) NativeEdit nativeEdit,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<NativeRead> nativeReads,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<DialogueTurn> dialogue,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<AddableComponent> addableComponents,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Valid FilterSelection filterChoice,
                       @JsonInclude(JsonInclude.Include.NON_NULL) RouteContext routeContext,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Route route,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Valid ChartSelection chartChoice,
                       @JsonInclude(JsonInclude.Include.NON_NULL) Boolean presetOnly,
                       @JsonInclude(JsonInclude.Include.NON_NULL) List<CheckFinding> checkFindings,
                       @JsonInclude(JsonInclude.Include.NON_NULL) CheckLayout checkLayout,
                       @JsonInclude(JsonInclude.Include.NON_NULL) CreationFrame creationFrame,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Valid IllustrationRequest illustration,
                       @JsonInclude(JsonInclude.Include.NON_NULL) @Valid CreativeContext creative) {
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route,
                    ChartSelection chartChoice, Boolean presetOnly, List<CheckFinding> checkFindings, CheckLayout checkLayout,
                    CreationFrame creationFrame, IllustrationRequest illustration) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route,
                    chartChoice, presetOnly, checkFindings, checkLayout, creationFrame, illustration, null);
        }

        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route,
                    ChartSelection chartChoice, Boolean presetOnly, List<CheckFinding> checkFindings, CheckLayout checkLayout,
                    CreationFrame creationFrame) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route,
                    chartChoice, presetOnly, checkFindings, checkLayout, creationFrame, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route,
                    ChartSelection chartChoice, Boolean presetOnly, List<CheckFinding> checkFindings, CheckLayout checkLayout) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route,
                    chartChoice, presetOnly, checkFindings, checkLayout, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route,
                    ChartSelection chartChoice, Boolean presetOnly, List<CheckFinding> checkFindings) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route,
                    chartChoice, presetOnly, checkFindings, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route,
                    ChartSelection chartChoice, Boolean presetOnly) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route,
                    chartChoice, presetOnly, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route,
                    ChartSelection chartChoice) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose, dashboardGrid,
                    nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route, chartChoice, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue,
                    List<AddableComponent> addableComponents, FilterSelection filterChoice, RouteContext routeContext, Route route) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose, dashboardGrid,
                    nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, routeContext, route, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId,
                    String draftRevision, String layout, String theme, List<Component> components, Plan plan, String purpose,
                    DashboardGrid dashboardGrid, NativeEdit nativeEdit, List<NativeRead> nativeReads,
                    List<DialogueTurn> dialogue, List<AddableComponent> addableComponents, FilterSelection filterChoice) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, addableComponents, filterChoice, null, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue, List<AddableComponent> addableComponents) {
            this(action,canvasType,datasetIds,targetId,draftRevision,layout,theme,components,plan,purpose,dashboardGrid,nativeEdit,nativeReads,dialogue,addableComponents,null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads, List<DialogueTurn> dialogue) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, dialogue, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid,
                    NativeEdit nativeEdit, List<NativeRead> nativeReads) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose,
                    dashboardGrid, nativeEdit, nativeReads, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose, DashboardGrid dashboardGrid) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose, dashboardGrid, null, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan, String purpose) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, purpose, null);
        }
        public Open(String action, String canvasType, List<String> datasetIds, String targetId, String draftRevision,
                    String layout, String theme, List<Component> components, Plan plan) {
            this(action, canvasType, datasetIds, targetId, draftRevision, layout, theme, components, plan, null);
        }
    }
    public record ReadChart(String viewId, io.dataease.extensions.view.dto.ChartExtRequest chartExtRequest) { }
    public record Read(String canvasType, List<ReadChart> charts) { }
    public record Proof(@NotBlank String sessionId, @NotBlank String executionId,
                        @NotBlank String contextVersion, @NotBlank String draftVersion) { }
    public record Application(@NotBlank String contextVersion, @NotBlank String draftVersion,
                              @NotBlank String action, @NotBlank String canvasType,
                              @NotBlank String resourceId, @NotNull Plan plan) { }
    public record LinkageApplication(@Valid @NotNull Application application, String expectedContentId) { }
    public record OuterParamApplication(@Valid @NotNull Application application, String expectedContentId, boolean commit) { }
    public record OuterParamResult(String contentId, Map<String,Object> before, Map<String,Object> after) { }
    public record AppliedLinkages(String contentId, Map<String, List<String>> trackInfo) { }

    public record JumpApplication(@Valid @NotNull Application application, String expectedContentId, String previewDigest, boolean commit) { }
    public record JumpResult(String contentId, String digest, Map<String,List<String>> before, Map<String,List<String>> after,
                             Map<String,Boolean> switches, io.dataease.api.visualization.response.VisualizationLinkJumpBaseResponse jumpInfo,
                             @JsonInclude(JsonInclude.Include.NON_NULL) AppliedLinkages linkages) {
        public JumpResult(String contentId, String digest, Map<String,List<String>> before, Map<String,List<String>> after,
                          Map<String,Boolean> switches, io.dataease.api.visualization.response.VisualizationLinkJumpBaseResponse jumpInfo) {
            this(contentId, digest, before, after, switches, jumpInfo, null);
        }
    }
}
