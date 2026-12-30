package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Dataset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Field;
import io.dataease.chart.dao.auto.mapper.CoreChartViewRepository;
import io.dataease.api.spreadsheet.SpreadsheetApi;
import io.dataease.api.spreadsheet.SpreadsheetLinkJumpService;
import io.dataease.api.spreadsheet.dto.SpreadsheetEditor;
import io.dataease.api.spreadsheet.vo.SpreadsheetTreeVO;
import io.dataease.api.visualization.vo.VisualizationLinkJumpTargetViewInfoVO;
import io.dataease.license.utils.LicenseUtil;
import io.dataease.model.BusiNodeRequest;
import io.dataease.visualization.server.VisualizationLinkJumpService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.function.Function;

/** Resolve user-visible names against published, readable targets. A name must identify exactly one option. */
@Component
final class VisualizationJumpTargets {
    record Option(String id, String name, boolean outer, Map<String,String> fields) {}
    private final VisualizationCatalog catalog;
    private final VisualizationLinkJumpService jumps;
    private final ObjectProvider<SpreadsheetApi> sheets;
    private final ObjectProvider<SpreadsheetLinkJumpService> sheetValidator;
    private final ObjectMapper json;
    private final CoreChartViewRepository charts;

    VisualizationJumpTargets(VisualizationCatalog catalog, VisualizationLinkJumpService jumps, ObjectProvider<SpreadsheetApi> sheets,
                             ObjectProvider<SpreadsheetLinkJumpService> sheetValidator, ObjectMapper json, CoreChartViewRepository charts) {
        this.catalog = catalog;
        this.jumps = jumps;
        this.sheets = sheets;
        this.sheetValidator = sheetValidator;
        this.json = json;
        this.charts = charts;
    }

    static <T> T one(Collection<T> values, java.util.function.Predicate<T> match) {
        var found = values.stream().filter(match).limit(2).toList();
        if (found.size() != 1) throw AiErrors.error("scope_changed");
        return found.getFirst();
    }

    void canvas(long id) {
        var entry = catalog.canvasTargets().target(String.valueOf(id));
        if (entry == null) throw AiErrors.error("scope_changed");
        catalog.verifyCanvasTarget(entry.id(), entry.type());
    }

    long spreadsheet(String name) {
        var api = sheets.getIfAvailable();
        if (!LicenseUtil.licenseValid() || api == null) throw AiErrors.error("forbidden");
        var request = new BusiNodeRequest();
        request.setBusiFlag("spreadsheet");
        var ids = new LinkedHashSet<Long>();
        collectSheets(api.tree(request), "", name, ids);
        return one(ids, id -> true);
    }

    private void collectSheets(List<SpreadsheetTreeVO> tree, String parent, String name, Set<Long> ids) {
        if (tree == null) return;
        for (var node : tree) {
            String path = node.getId() == 0 ? parent : parent.isBlank() ? node.getName() : parent + "/" + node.getName();
            if (Boolean.TRUE.equals(node.getLeaf())) {
                if (node.getStatus() != null && node.getStatus() > 0 && (name.equals(path) || name.equals(node.getName()))) ids.add(node.getId());
            } else collectSheets(node.getChildren(), path, name, ids);
        }
    }

    void verifySheet(long id, List<VisualizationLinkJumpTargetViewInfoVO> mapping) {
        var service = sheetValidator.getIfAvailable();
        if (!LicenseUtil.licenseValid() || service == null) throw AiErrors.error("forbidden");
        service.validateTargets(id,mapping);
    }

    Map<String,Object> directory(long id) {
        var choices = canvasOptions(id);
        var sources = choices.stream().map(o -> o.fields().get("dataset")).filter(Objects::nonNull)
                .distinct().limit(12).toList();
        Map<String,Object> datasets = new LinkedHashMap<>();
        Map<String,String> aliases = new HashMap<>();
        if (!sources.isEmpty()) for (var ds : catalog.readableJumpSources(sources).datasets()) {
            String alias = "t" + (aliases.size() + 1);
            aliases.put(ds.id(), alias);
            datasets.put(alias, ds.fields().stream().limit(64)
                    .map(f -> Map.of("name", f.name(), "type", f.deType())).toList());
        }
        List<Map<String,String>> receivers = new ArrayList<>();
        for (var option : choices) {
            if (option.name() == null || option.name().isBlank()) continue;
            String dataset = option.fields().get("dataset");
            if (dataset == null) receivers.add(Map.of("target", option.name(), "kind", option.outer() ? "parameter" : "filter"));
            else if (aliases.containsKey(dataset)) receivers.add(Map.of("target", option.name(), "kind", "chart", "fields", aliases.get(dataset)));
            if (receivers.size() == 64) break;
        }
        return Map.of("receivers", receivers, "fields", datasets);
    }

    private Dataset readableSource(String datasetId) {
        return one(catalog.read(List.of(datasetId)).datasets(), d -> d.id().equals(datasetId));
    }

    private Map<String,String> readableFields(String datasetId) {
        var source = readableSource(datasetId);
        Map<String,String> fields = new LinkedHashMap<>();
        source.fields().forEach(f -> fields.put(f.id(),f.name()));
        return fields;
    }

    List<Option> canvasOptions(long id) {
        canvas(id);
        var details = jumps.viewTableDetailList(id);
        List<Option> options = new ArrayList<>();
        // The native selector returns each chart's fields but does not populate its tableId.
        // Use the published chart owner for the dataset authorization check.
        var viewIds = details.getVisualizationViewTables().stream().map(v -> v.getId()).toList();
        for (var view : charts.findAllById(viewIds)) {
            if (view.getTableId() == null || !Objects.equals(view.getSceneId(),id)) continue;
            options.add(new Option(view.getId().toString(),view.getTitle(),false,Map.of("dataset",view.getTableId().toString())));
        }
        details.getOutParamsJumpInfo().forEach(p -> options.add(new Option(p.getId(),p.getTitle(),true,Map.of())));
        for (var item : parse(details.getBashComponentData())) if ("VQuery".equals(item.path("component").asText())) {
            for (var filter : item.path("propValue")) options.add(new Option(filter.path("id").asText(),filter.path("name").asText(),false,Map.of()));
        }
        return options;
    }

    private List<Option> sheetOptions(long id) {
        verifySheet(id,List.of());
        var req = new SpreadsheetEditor();
        req.setId(id);
        var workbook = parse(sheets.getObject().findById(req).getSheetData());
        List<Option> result = new ArrayList<>();
        for (var resource : workbook.path("resources")) {
            String kind = resource.path("name").asText();
            if (!Set.of("SHEET_DATAEASE_FILTER_PLUGIN","SHEET_DATAEASE_DETAIL_TABLE_PLUGIN","SHEET_DATAEASE_PIVOT_TABLE_PLUGIN").contains(kind)) continue;
            var content = parse(resource.path("data").asText());
            if (kind.equals("SHEET_DATAEASE_FILTER_PLUGIN")) {
                if (content.path("visible").asBoolean()) for (var filter : content.path("conditions"))
                    result.add(new Option(filter.path("id").asText(),filter.path("name").asText(),false,Map.of()));
                continue;
            }
            for (var plugin : content) {
                var location = plugin.path("placement");
                String sheetId = location.path("sheetId").asText();
                if (!workbook.path("sheets").has(sheetId)) continue;
                String label = workbook.path("sheets").path(sheetId).path("name").asText(sheetId) + "!" + location.path("startCell").asText("A1");
                var style = plugin.path("style").path("base");
                if (style.path("customBlockName").asBoolean() && !style.path("blockName").asText().isBlank()) label = style.path("blockName").asText();
                Map<String,String> fields = new LinkedHashMap<>();
                fields.put("sheetDataset",plugin.path("data").path("datasetId").asText());
                var zones = plugin.path("data").path("zones");
                for (String axis : List.of("fields","rows","columns")) for (var f : zones.path(axis))
                    fields.put(f.path("id").asText(),"");
                result.add(new Option(plugin.path("id").asText(),label,false,fields));
            }
        }
        return result;
    }

    List<VisualizationLinkJumpTargetViewInfoVO> mappings(long id, boolean sheet, List<?> requested,
                                                         Function<String,Long> source, Function<String,Long> filter) {
        if (requested.isEmpty()) return List.of();
        List<Option> choices = sheet ? sheetOptions(id) : canvasOptions(id);
        List<VisualizationLinkJumpTargetViewInfoVO> result = new ArrayList<>();
        Set<List<String>> unique = new HashSet<>();
        Map<String,Map<String,String>> readable = new HashMap<>();
        for (var item : requested) {
            var row = (Map<?,?>) item;
            boolean fromFilter = row.containsKey("sourceFilter");
            if (fromFilter && sheet) throw AiErrors.error("scope_changed");
            var option = one(choices, o -> Objects.equals(o.name(), row.get("target")) && (!fromFilter || o.outer())
                    && row.containsKey("field") == o.fields().containsKey(sheet ? "sheetDataset" : "dataset"));
            var target = new VisualizationLinkJumpTargetViewInfoVO();
            target.setTargetType(fromFilter ? "outerParams" : "view");
            target.setSourceFieldActiveId(fromFilter ? filter.apply((String) row.get("sourceFilter")) : source.apply((String) row.get("source")));
            target.setTargetViewId(option.id());
            String dataset = option.fields().get(sheet ? "sheetDataset" : "dataset");
            if (dataset == null) {
                if (row.containsKey("field")) throw AiErrors.error("scope_changed");
                target.setTargetFieldId("1000001");
            } else {
                var fields = readable.computeIfAbsent(dataset,this::readableFields);
                target.setTargetFieldId(one(fields.entrySet(), f -> f.getValue().equals(row.get("field"))
                        && (!sheet || option.fields().containsKey(f.getKey()))).getKey());
            }
            if (!unique.add(List.of(target.getTargetType(),target.getSourceFieldActiveId().toString(),target.getTargetViewId(),target.getTargetFieldId())))
                throw AiErrors.error("invalid");
            result.add(target);
        }
        return result;
    }

    void verifyCanvasMappings(long id, List<VisualizationLinkJumpTargetViewInfoVO> mapping, Map<Long,Integer> sourceTypes) {
        if (mapping.isEmpty()) return;
        var options = canvasOptions(id);
        Map<String,Dataset> readable = new HashMap<>();
        for (var link : mapping) {
            var option = one(options,o -> o.id().equals(link.getTargetViewId()));
            if (!Set.of("view","outerParams").contains(link.getTargetType())
                    || "outerParams".equals(link.getTargetType()) && !option.outer()) throw AiErrors.error("scope_changed");
            String dataset = option.fields().get("dataset");
            if (dataset == null) {
                if (!"1000001".equals(link.getTargetFieldId())) throw AiErrors.error("scope_changed");
            } else {
                Field target = one(readable.computeIfAbsent(dataset, this::readableSource).fields(), f -> f.id().equals(link.getTargetFieldId()));
                if (!NativeChartBindings.compatible(sourceTypes.get(link.getSourceFieldActiveId()), target.deType())) throw AiErrors.error("scope_changed");
            }
        }
    }

    JsonNode parse(String data) {
        try { return json.readTree(data == null || data.isBlank() ? "[]" : data); }
        catch (com.fasterxml.jackson.core.JsonProcessingException e) { throw AiErrors.error("scope_changed"); }
    }
}
