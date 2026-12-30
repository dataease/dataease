package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.support.AiErrors;
import io.dataease.chart.manage.ChartViewQueryManage;
import io.dataease.extensions.view.dto.ChartViewDTO;
import jakarta.annotation.Resource;
import io.dataease.api.ai.conversation.AiVisualizationDtos.*;
import io.dataease.api.visualization.dto.VisualizationLinkJumpDTO;
import io.dataease.api.visualization.dto.VisualizationLinkJumpInfoDTO;
import io.dataease.api.visualization.request.VisualizationDraftRevision;
import io.dataease.api.visualization.vo.VisualizationLinkJumpTargetViewInfoVO;
import io.dataease.visualization.dao.auto.entity.SnapshotCoreChartView;
import io.dataease.visualization.dao.auto.mapper.SnapshotCoreChartViewRepository;
import io.dataease.visualization.dao.auto.mapper.SnapshotDataVisualizationInfoRepository;
import io.dataease.visualization.server.VisualizationLinkJumpService;
import io.dataease.visualization.manage.VisualizationDraftManage;
import org.apache.commons.codec.digest.DigestUtils;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class VisualizationJumpEdits {
    private static final Pattern URL_FIELD = Pattern.compile("\\[([^\\[\\]]{1,256})]");
    private final VisualizationCatalog catalog;
    private final VisualizationJumpTargets targets;
    private final VisualizationLinkJumpService service;
    private final SnapshotCoreChartViewRepository charts;
    private final SnapshotDataVisualizationInfoRepository canvases;
    private final VisualizationDraftManage drafts;
    private final ObjectMapper json;
    @Resource
    private VisualizationLinkageEdits linkages;
    @Resource
    private ChartViewQueryManage chartQuery;

    public VisualizationJumpEdits(VisualizationCatalog catalog, VisualizationJumpTargets targets, VisualizationLinkJumpService service,
                                  SnapshotCoreChartViewRepository charts, SnapshotDataVisualizationInfoRepository canvases,
                                  VisualizationDraftManage drafts, ObjectMapper json) {
        this.catalog = catalog;
        this.targets = targets;
        this.service = service;
        this.charts = charts;
        this.canvases = canvases;
        this.drafts = drafts;
        this.json = json;
    }

    private record Axis(Set<Long> clicks, Set<Long> references, Map<Long,String> names, Map<Long,String> filters,
                        Map<Long,Integer> types) {
        long find(String name, Set<Long> allowed) {
            return VisualizationJumpTargets.one(allowed, id -> name.equals(names.get(id)));
        }
    }
    private record Resolved(long chart, Boolean active, VisualizationLinkJumpDTO rules, boolean changedRules) { }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public Map<String,Object> describe(long canvas, String id) {
        var chart = charts.findById(VisualizationCatalog.id(id)).orElseThrow(() -> AiErrors.error("scope_changed"));
        if (!Objects.equals(chart.getSceneId(),canvas) || chart.getTableId() == null) throw AiErrors.error("scope_changed");
        var draft = canvases.findById(canvas).orElseThrow(() -> AiErrors.error("scope_changed"));
        var axes = axes(chart,draft.getComponentData());
        var selected = service.queryWithViewId(canvas,chart.getId());
        List<Map<String,Object>> rules = new ArrayList<>();
        for (var row : selected.getLinkJumpInfoArray()) {
            if (!axes.clicks().contains(row.getSourceFieldId()) || row.getLinkType() == null) continue;
            Map<String,Object> rule = new LinkedHashMap<>();
            rule.put("source",axes.names().get(row.getSourceFieldId()));
            rule.put("enabled", Boolean.TRUE.equals(row.getChecked()));
            rule.put("type", row.getLinkType());
            rule.put("open", row.getJumpType());
            rule.put("size", row.getWindowSize());
            rule.put("mappingCount", row.getTargetViewInfoList().size());
            rules.add(rule);
        }
        return Map.of("clickFields",axes.clicks().stream().map(axes.names()::get).toList(),
                "referenceFields",axes.references().stream().map(axes.names()::get).toList(),
                "sourceFilters",axes.filters().values(),"rules",rules);
    }

    @Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
    public Map<String,Object> destinations(NativeCanvasTargets pages, String purpose) {
        Map<String,Object> result = new LinkedHashMap<>();
        String text = Objects.toString(purpose, "");
        for (var entry : pages.directory(text)) {
            if (!VisualizationCandidates.mentions(text, entry.get("name")) && !VisualizationCandidates.mentions(text, entry.get("path"))) continue;
            var alias = entry.get("id");
            result.put(alias, targets.directory(VisualizationCatalog.id(pages.convert(alias, false))));
            if (result.size() == 3) break;
        }
        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public JumpResult execute(JumpApplication request, Plan verified, boolean commit) {
        var application = request.application();
        long canvas = VisualizationCatalog.id(application.resourceId());
        catalog.destination(application.action(), application.canvasType(), application.resourceId());
        var changes = verified.changes();
        NativeJumpRules.requireInteractions(changes);
        if (!NativeJumpRules.contains(changes) && changes.stream().allMatch(c -> Collections.disjoint(c.values().keySet(), NativeJumpRules.LINKS)))
            throw AiErrors.error("invalid");
        var draft = canvases.findById(canvas).orElseThrow(() -> AiErrors.error("scope_changed"));
        if (!Objects.equals(draft.getContentId(), request.expectedContentId())) throw AiErrors.error("scope_changed");
        var patches = new LinkedHashMap<Long,Map<String,Object>>();
        List<NativeChange> edges = new ArrayList<>();
        Map<Long,String> drills = new LinkedHashMap<>();
        for (var change : changes) {
            var links = new LinkedHashMap<String,Object>();
            long source = VisualizationCatalog.id(change.id());
            change.values().forEach((key, value) -> {
                if (NativeJumpRules.LINKS.contains(key)) links.put(key, value);
                else if ("/drillFields".equals(key)) drills.put(source, drillFields(canvas, source, value));
                else patches.computeIfAbsent(source, ignored -> new LinkedHashMap<>()).put(key, value);
            });
            if (!links.isEmpty()) edges.add(new NativeChange("set", "canvasViewInfo", change.id(), links, null, null));
        }
        List<Resolved> resolved = new ArrayList<>();
        Map<String,List<String>> before = new LinkedHashMap<>();
        Map<String,List<String>> after = new LinkedHashMap<>();
        Map<String,Boolean> switches = new LinkedHashMap<>();
        for (var e : patches.entrySet()) {
            long source = e.getKey();
            var chart = charts.findById(source).orElseThrow(() -> AiErrors.error("scope_changed"));
            if (!Objects.equals(chart.getSceneId(),canvas) || chart.getTableId() == null) throw AiErrors.error("scope_changed");
            var axes = axes(chart, draft.getComponentData());
            var rule = service.queryWithViewId(canvas,source);
            if (rule == null) throw AiErrors.error("scope_changed");
            String key = Long.toString(source);
            before.put(key, display(rule,axes));
            boolean changed = e.getValue().containsKey(NativeJumpRules.RULES);
            Set<Long> enabledBefore = new HashSet<>();
            rule.getLinkJumpInfoArray().stream().filter(r -> Boolean.TRUE.equals(r.getChecked())).forEach(r -> enabledBefore.add(r.getSourceFieldId()));
            if (changed) {
                var edits = (List<?>) e.getValue().get(NativeJumpRules.RULES);
                if (edits.isEmpty()) rule.getLinkJumpInfoArray().clear();
                else for (var raw : edits) patch(rule,axes,(Map<?,?>)raw);
            }
            Boolean active = (Boolean)e.getValue().get(NativeJumpRules.ACTIVE);
            if (active == null && changed && rule.getLinkJumpInfoArray().stream().anyMatch(r ->
                    Boolean.TRUE.equals(r.getChecked()) && !enabledBefore.contains(r.getSourceFieldId()))) active = true;
            if (Boolean.TRUE.equals(active)) {
                for (var row : rule.getLinkJumpInfoArray()) {
                    if (Boolean.TRUE.equals(row.getChecked()) && axes.clicks().contains(row.getSourceFieldId()))
                        patch(rule,axes,Map.of("source",axes.names().get(row.getSourceFieldId()),"enabled",true));
                }
            }
            if (active != null) switches.put(key,active);
            after.put(key,display(rule,axes));
            resolved.add(new Resolved(source,active,rule,changed));
        }
        String checksum;
        try {
            // Existing native row identities and the resolved destination mappings participate in the receipt.
            checksum = DigestUtils.sha256Hex(json.writeValueAsBytes(List.of(resolved, edges, drills)));
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw AiErrors.error("invalid"); }
        String revision = request.expectedContentId();
        if (commit) {
            if (!checksum.equals(request.previewDigest())) throw AiErrors.error("scope_changed");
            for (var result : resolved) {
                String next = UUID.randomUUID().toString();
                var cas = new VisualizationDraftRevision(true,revision,next);
                if (result.changedRules()) {
                    result.rules().setRevision(cas);
                    if (result.rules().getLinkJumpInfoArray().isEmpty()) service.removeJumpSet(result.rules());
                    else service.updateJumpSet(result.rules());
                } else drafts.lockForAssociation(canvas,cas);
                if (result.active() != null) {
                    charts.updateJumpActiveById(result.chart(), result.active());
                    // Keep the managed entity in sync if the same chart also changes linkages or drill levels.
                    charts.findById(result.chart()).orElseThrow(() -> AiErrors.error("scope_changed")).setJumpActive(result.active());
                }
                revision = next;
            }
        }
        AppliedLinkages applied = edges.isEmpty() ? null : linkages.execute(application, edges, revision, commit);
        if (applied != null) revision = applied.contentId();
        if (commit) drills.forEach((id, fields) ->
                charts.findById(id).orElseThrow(() -> AiErrors.error("scope_changed")).setDrillFields(fields));
        return new JumpResult(revision, checksum, before, after, switches,
                commit && !resolved.isEmpty() ? service.queryVisualizationJumpInfo(canvas,"snapshot") : null, applied);
    }

    // Resolve the same native dimension objects as getFieldByDQ. Never persist model-supplied field metadata.
    private String drillFields(long canvas, long id, Object requested) {
        var chart = charts.findById(id).orElseThrow(() -> AiErrors.error("scope_changed"));
        if (!Objects.equals(chart.getSceneId(), canvas) || chart.getTableId() == null || !(requested instanceof List<?> order)
                || new HashSet<>(order).size() != order.size()) throw AiErrors.error("scope_changed");
        String table = chart.getTableId().toString();
        var dataset = VisualizationJumpTargets.one(catalog.read(List.of(table)).datasets(), ds -> ds.id().equals(table));
        var query = new ChartViewDTO();
        query.setType(chart.getType());
        var available = chartQuery.listByDQ(chart.getTableId(), id, query).get("dimensionList");
        var existing = new HashMap<String,JsonNode>();
        for (var old : targets.parse(chart.getDrillFields())) existing.put(old.path("id").asText(), old);
        List<Object> fields = new ArrayList<>();
        for (var ref : order) {
            VisualizationJumpTargets.one(dataset.fields(), f -> f.id().equals(ref) && "d".equals(f.groupType()) && !f.agg());
            var field = VisualizationJumpTargets.one(available, f -> Objects.toString(f.getId()).equals(ref));
            fields.add(existing.containsKey(ref) ? existing.get(ref) : field);
        }
        try {
            return json.writeValueAsString(fields);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw AiErrors.error("invalid");
        }
    }

    private Axis axes(SnapshotCoreChartView chart,String components) {
        var data = catalog.read(List.of(chart.getTableId().toString())).datasets();
        var ds = VisualizationJumpTargets.one(data,d -> d.id().equals(chart.getTableId().toString()));
        Map<Long,String> names = new LinkedHashMap<>();
        Map<Long,Integer> types = new HashMap<>();
        ds.fields().forEach(f -> {
            names.put(Long.valueOf(f.id()), f.name());
            types.put(Long.valueOf(f.id()), f.deType());
        });
        Set<Long> references = new LinkedHashSet<>(), clicks = new LinkedHashSet<>();
        ids(references,chart.getXAxis(),chart.getXAxisExt(),chart.getDrillFields());
        clicks.addAll(references);
        String type = chart.getType();
        if (type.contains("stack") && targets.parse(chart.getExtStack()).size() > 2) {
            var y = targets.parse(chart.getYAxis());
            if (!y.isEmpty()) references.add(y.get(0).path("id").asLong());
            ids(references,chart.getYAxisExt());
            clicks.addAll(references);
        } else if (Set.of("table-normal","table-info","table-pivot","indicator").contains(type)) {
            ids(clicks,chart.getYAxis(),chart.getYAxisExt());
        } else if ("multi-scatter".equals(type)) {
            ids(references,chart.getYAxis(),chart.getExtColor(),chart.getExtBubble(),chart.getYAxisExt());
            clicks.clear();
            ids(clicks,chart.getExtColor());
        }
        if (type.contains("chart-mix")) {
            ids(references,chart.getExtStack(),chart.getExtBubble());
            ids(clicks,chart.getExtStack(),chart.getExtBubble());
        }
        references.retainAll(names.keySet());
        clicks.retainAll(names.keySet());
        var filters = new HashMap<Long,String>();
        filters(targets.parse(components),chart.getId().toString(),filters);
        return new Axis(clicks, references, names, filters, types);
    }

    private void ids(Set<Long> out, String... axes) {
        for (var raw : axes) for (JsonNode field : targets.parse(raw)) out.add(field.path("id").asLong());
    }
    private void filters(JsonNode items, String source, Map<Long,String> found) {
        for (var item : items) {
            switch (item.path("component").asText()) {
                case "VQuery" -> {
                    for (var filter : item.path("propValue")) for (var view : filter.path("checkedFields")) {
                        if (view.asText().equals(source)) found.put(filter.path("id").asLong(),filter.path("name").asText());
                    }
                }
                case "Group" -> filters(item.path("propValue"),source,found);
                case "DeTabs" -> { for (var tab : item.path("propValue")) filters(tab.path("componentData"),source,found); }
                default -> { }
            }
        }
    }

    private void patch(VisualizationLinkJumpDTO rule,Axis axes,Map<?,?> edit) {
        long source = axes.find((String)edit.get("source"),axes.clicks());
        var info = VisualizationJumpTargets.one(rule.getLinkJumpInfoArray(), i -> Objects.equals(i.getSourceFieldId(),source));
        if (edit.size() == 2 && Boolean.FALSE.equals(edit.get("enabled"))) {
            info.setChecked(false);
            return;
        }
        String was = info.getLinkType();
        String type = edit.get("type") instanceof String t ? t : was;
        if (type == null) type = "outer";
        boolean sheet = type.equals("spreadsheet");
        Long previousTarget = info.getTargetDvId();
        if (was != null && !was.equals(type)) {
            info.setContent(null);
            info.setTargetDvId(null);
            info.setTargetViewInfoList(List.of());
        }
        info.setLinkType(type);
        if (edit.get("enabled") instanceof Boolean enabled) info.setChecked(enabled);
        else if (was == null && (edit.containsKey("url") || edit.containsKey("targetCanvas") || edit.containsKey("targetSpreadsheet")))
            info.setChecked(true);
        if (edit.get("open") instanceof String open) info.setJumpType(open);
        if (info.getJumpType() == null) info.setJumpType("_blank");
        if (edit.get("size") instanceof String size) {
            if (!"newPop".equals(info.getJumpType())) throw AiErrors.error("invalid");
            info.setWindowSize(size);
        }
        if (info.getWindowSize() == null) info.setWindowSize("middle");
        if (type.equals("outer")) {
            if (edit.containsKey("targetCanvas") || edit.containsKey("targetSpreadsheet") || edit.containsKey("mappings")) throw AiErrors.error("invalid");
            if (edit.get("url") instanceof String url) info.setContent(url(url, axes, false));
            if (Boolean.TRUE.equals(info.getChecked())) {
                if (info.getContent() == null || info.getContent().isBlank()) throw AiErrors.error("invalid");
                url(info.getContent(),axes,true);
            }
            return;
        }
        if (edit.containsKey("url") || edit.containsKey(sheet ? "targetCanvas" : "targetSpreadsheet")) throw AiErrors.error("invalid");
        if (edit.get("targetCanvas") instanceof String id) info.setTargetDvId(VisualizationCatalog.id(id));
        if (edit.get("targetSpreadsheet") instanceof String label) info.setTargetDvId(targets.spreadsheet(label));
        Long id = info.getTargetDvId();
        if (id == null) {
            if (Boolean.TRUE.equals(info.getChecked()) || edit.containsKey("mappings")) throw AiErrors.error("invalid");
            return;
        }
        if (!sheet) targets.canvas(id);
        if (!Objects.equals(previousTarget,id)) info.setTargetViewInfoList(List.of());
        if (edit.get("mappings") instanceof List<?> mappings) {
            Set<Long> allowed = new HashSet<>(axes.references());
            if (sheet) allowed.addAll(axes.clicks());
            info.setTargetViewInfoList(targets.mappings(id,sheet,mappings,n -> axes.find(n,allowed),n ->
                    VisualizationJumpTargets.one(axes.filters().entrySet(), f -> n.equals(f.getValue())).getKey()));
        }
        for (var mapping : info.getTargetViewInfoList()) {
            Long field = mapping.getSourceFieldActiveId();
            if ("outerParams".equals(mapping.getTargetType()) ? sheet || !axes.filters().containsKey(field) :
                    !axes.references().contains(field) && !(sheet && axes.clicks().contains(field))) throw AiErrors.error("scope_changed");
        }
        if (sheet) targets.verifySheet(id,info.getTargetViewInfoList());
        else targets.verifyCanvasMappings(id, info.getTargetViewInfoList(), axes.types());
    }

    private String url(String raw, Axis axes, boolean nativeIds) {
        // JumpSetOuterContentEditor offers both clicked and referenced chart fields.
        var linkFields = new HashSet<>(axes.references());
        linkFields.addAll(axes.clicks());
        var matcher = URL_FIELD.matcher(raw);
        var sanitized = new StringBuffer();
        var nativeUrl = new StringBuffer();
        int pos = 0;
        while (matcher.find()) {
            String ref = matcher.group(1);
            long id = nativeIds ? VisualizationJumpTargets.one(linkFields, field -> field.toString().equals(ref)) : axes.find(ref,linkFields);
            nativeUrl.append(raw,pos,matcher.start()).append('[').append(id).append(']');
            matcher.appendReplacement(sanitized, Matcher.quoteReplacement("field"));
            pos = matcher.end();
        }
        matcher.appendTail(sanitized);
        String location = sanitized.toString();
        if (!(location.startsWith("http://") || location.startsWith("https://")) || !NativeVisualEdit.safeLocation(location,false)
                || location.contains("[") || location.contains("]") || raw.substring(0,raw.indexOf("://") + 3).contains("[")
                || raw.substring(raw.indexOf("://") + 3).split("[/?#]",2)[0].contains("[")) throw AiErrors.error("invalid");
        return nativeUrl.append(raw.substring(pos)).toString();
    }

    private List<String> display(VisualizationLinkJumpDTO rules, Axis axes) {
        var lines = new ArrayList<String>();
        for (var rule : rules.getLinkJumpInfoArray()) {
            if (rule.getLinkType() == null || !axes.clicks().contains(rule.getSourceFieldId())) continue;
            String target = rule.getContent();
            if (!"outer".equals(rule.getLinkType())) target = Objects.toString(rule.getTargetDvId(),"");
            String summary = axes.names().get(rule.getSourceFieldId()) + " · " + rule.getLinkType() + " · " + target + " · "
                    + rule.getJumpType() + ("newPop".equals(rule.getJumpType()) ? "/" + rule.getWindowSize() : "")
                    + " · " + String.valueOf(Boolean.TRUE.equals(rule.getChecked()));
            for (VisualizationLinkJumpTargetViewInfoVO p : rule.getTargetViewInfoList()) summary += " · "
                    + axes.names().getOrDefault(p.getSourceFieldActiveId(),axes.filters().getOrDefault(p.getSourceFieldActiveId(),"?"))
                    + " → " + p.getTargetViewId() + "/" + p.getTargetFieldId();
            lines.add(summary);
        }
        return lines;
    }
}
