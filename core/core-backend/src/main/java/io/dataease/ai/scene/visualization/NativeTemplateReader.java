package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.TemplateRequest;
import io.dataease.api.ai.conversation.AiVisualizationTemplate;
import io.dataease.api.ai.conversation.AiVisualizationTemplate.Plot;
import io.dataease.api.material.vo.MaterialBundle;
import io.dataease.api.material.vo.MaterialBundleEntry;
import io.dataease.chart.manage.ChartConfigConverter;
import io.dataease.template.dao.auto.mapper.VisualizationTemplateRepository;
import io.dataease.template.manage.TemplateCenterManage;
import io.dataease.utils.MaterialDocuments;
import io.dataease.visualization.manage.ImportedImageManage;
import org.springframework.stereotype.Component;

import java.util.Base64;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * The interactive "apply template" endpoint persists example views and files.
 * Authoring needs one read-only snapshot, with image bytes owned by the draft
 * until the ordinary editor save, and no access to the sample data.
 */
@Component
final class NativeTemplateReader {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Set<String> SOURCES = Set.of("market", "manage");
    // Discard inline image/link tags from exported TinyMCE text; only packaged image layers are portable.
    // The editor still runs its standard DOM sanitizer on the resulting untrusted markup.
    private static final Pattern INLINE_MEDIA = Pattern.compile("(?i)</?(?:img|a)\\b[^<>]*+>");
    private final TemplateCenterManage templates;
    private final VisualizationTemplateRepository local;
    private final ImportedImageManage images;

    NativeTemplateReader(TemplateCenterManage templates, VisualizationTemplateRepository local, ImportedImageManage images) {
        this.templates = templates;
        this.local = local;
        this.images = images;
    }

    AiVisualizationTemplate read(TemplateRequest request) {
        if (!SOURCES.contains(request.source()) || !request.id().matches("[a-zA-Z0-9_-]{1,96}"))
            throw AiErrors.error("invalid");
        boolean market = "market".equals(request.source());
        var directory = market ? templates.searchTemplate() : templates.searchLocalTemplate();
        String kind = "dashboard".equals(request.canvasType()) ? "PANEL" : "SCREEN";
        if (directory == null || directory.getContents() == null || directory.getContents().stream().noneMatch(item ->
                request.source().equals(item.getSource()) && request.id().equals(item.getId())
                        && kind.equals(item.getTemplateType()) && !Boolean.FALSE.equals(item.getShowFlag())))
            throw AiErrors.error("scope_changed");
        try {
            if (!market) {
                var item = local.findById(request.id()).orElseThrow(() -> AiErrors.error("scope_changed"));
                return draft(request.canvasType(), item.getDvType(), item.getVersion(), item.getTemplateStyle(),
                        item.getTemplateData(), item.getDynamicData(), null, null, request.id());
            }
            var item = templates.getTemplateFromMarketV2(request.id());
            if (item == null) throw AiErrors.error("scope_changed");
            return draft(request.canvasType(), item.getDvType(), item.getVersion(), item.getCanvasStyleData(),
                    item.getComponentData(), item.getDynamicData(), item.getStaticResource(), item.getMaterialBundle(), null);
        } catch (JsonProcessingException | IllegalArgumentException invalid) {
            throw AiErrors.error("invalid");
        }
    }

    AiVisualizationTemplate draft(String target, String type, Integer version, String style, String components,
                                  String dynamic, String resources, MaterialBundle bundle, String sourceId)
            throws JsonProcessingException {
        if (!target.equals(type) || style == null || components == null || !(JSON.readTree(style) instanceof ObjectNode sheet))
            throw AiErrors.error("invalid");
        // Validate the original package before removing unused mobile backgrounds,
        // external actions, chart rows and hidden sheets from the projection.
        if (bundle != null) images.validatePreview(bundle, style, components);
        sheet.retain("width", "height", "scale", "scaleWidth", "scaleHeight", "screenAdaptor", "dashboardAdaptor",
                "actualWidth", "actualHeight",
                "backgroundColorSelect", "backgroundImageEnable", "backgroundType", "background", "openCommonStyle",
                "opacity", "fontSize", "fontFamily", "themeId", "color", "backgroundColor", "dashboard", "component");
        retain(sheet.path("dashboard"), "themeColor", "gap", "gapMode", "gapSize", "showGrid", "matrixBase");
        retain(sheet.path("component"), "chartTitle", "chartColor", "chartCommonStyle", "filterStyle", "tabStyle",
                "seniorStyleSetting");
        retain(sheet.path("component").path("chartTitle"), "show", "fontSize", "color", "fontFamily", "fontShadow",
                "hPosition", "vPosition", "isBolder", "isItalic", "letterSpace", "modifyName", "remarkBackgroundColor");
        retain(sheet.path("component").path("seniorStyleSetting"), "drillLayerColor", "linkageIconColor", "pagerColor");
        style = sheet.toString();
        JsonNode tree = JSON.readTree(components);
        if (!tree.isArray() || tree.isEmpty()) throw AiErrors.error("invalid");
        var plots = new LinkedHashMap<String, Plot>();
        collect(tree, dynamic == null || dynamic.isBlank() ? JSON.createObjectNode() : JSON.readTree(dynamic), plots, 0);
        components = tree.toString();
        var omitted = new HashSet<String>();
        if (bundle != null) {
            var used = MaterialDocuments.images(style, components);
            var projection = new MaterialBundle();
            bundle.getFiles().stream().filter(f -> used.contains(f.getReference())).forEach(projection.getFiles()::add);
            bundle = projection.getFiles().isEmpty() ? null : projection;
        } else if (sourceId == null) {
            var files = new LinkedHashMap<String, String>();
            bundle = packageImages(style, components, resources, files, omitted);
            if (!omitted.isEmpty()) {
                removeBackground(sheet, "background", omitted);
                removeBackground(sheet.path("component").path("chartCommonStyle"), "outerImage", omitted);
                removeDecorations(tree, omitted);
                style = sheet.toString();
                components = tree.toString();
                if (MaterialDocuments.images(style, components).stream().anyMatch(omitted::contains))
                    throw AiErrors.error("invalid");
            }
            if (!files.isEmpty()) {
                components = MaterialDocuments.remap(components, files);
                style = MaterialDocuments.remap(style, files);
            }
        }
        if (bundle != null) images.validatePreview(bundle, style, components);
        return new AiVisualizationTemplate(style, components, version, target, plots, bundle, sourceId, omitted.size());
    }

    private static void retain(JsonNode value, String... names) {
        if (value instanceof ObjectNode object) object.retain(names);
    }

    // Template exports can include stale chart dictionary entries. Traverse only the actual layers.
    private static void collect(JsonNode items, JsonNode data, Map<String, Plot> plots, int depth) {
        if (!items.isArray() || depth > 24 || items.size() > 512) throw AiErrors.error("invalid");
        for (var node : items) {
            if (!(node instanceof ObjectNode item)) throw AiErrors.error("invalid");
            item.retain("id", "component", "innerType", "propValue", "style", "commonBackground", "x", "y", "sizeX",
                    "sizeY", "groupStyle", "matrixStyle", "isShow", "category", "render", "isPlugin", "formatInfo",
                    "canvasId", "dashboardHidden", "maintainRadio", "aspectRatio", "multiDimensional", "titleBackground",
                    "carousel");
            retain(item.path("multiDimensional"), "enable", "x", "y", "z");
            retain(item.path("carousel"), "enable", "time");
            retain(item.path("titleBackground"), "enable", "multiply", "active", "inActive");
            if (!item.path("commonBackground").isObject()) item.putObject("commonBackground");
            retain(item.path("formatInfo"), "openMode", "showWeek", "showDate", "dateFormat", "timeFormat");
            var value = item.path("propValue");
            switch (item.path("component").asText()) {
                case "Group" -> collect(value, data, plots, depth + 1);
                case "DeTabs" -> {
                    if (!value.isArray() || value.size() > 512) throw AiErrors.error("invalid");
                    for (var page : value) {
                        if (!(page instanceof ObjectNode tab)) throw AiErrors.error("invalid");
                        tab.retain("name", "title", "componentData", "closable");
                        if (!tab.hasNonNull("componentData")) tab.putArray("componentData");
                        collect(tab.path("componentData"), data, plots, depth + 1);
                    }
                }
                case "VQuery", "DeScreen" -> item.putArray("propValue");
                case "Picture" -> retain(value, "url", "flip");
                case "DeTimeClock" -> retain(value, "format", "fontFamily", "fontSize", "fontWeight", "color");
                case "UserView" -> {
                    String id = item.path("id").asText();
                    JsonNode raw = data.path(id);
                    if ("rich-text".equals(item.path("innerType").asText()) && value instanceof ObjectNode rich) {
                        rich.retain("textValue", "verticalAlign");
                        rich.put("textValue", INLINE_MEDIA.matcher(rich.path("textValue").asText("")).replaceAll(""));
                    } else item.putObject("propValue");
                    if (raw.isMissingNode() || raw.isNull()) continue;
                    var view = ChartConfigConverter.fromTemplate(raw.isTextual() ? raw.textValue() : raw);
                    plots.put(id, NativeTemplatePlot.from(view));
                }
                default -> item.putObject("propValue");
            }
        }
    }

    private static void removeBackground(JsonNode owner, String property, Set<String> omitted) {
        if (owner instanceof ObjectNode style && omitted.contains(style.path(property).asText(""))) {
            style.remove(property);
            style.put("backgroundImageEnable", false);
        }
    }

    // Only legacy market packages can lose an optional picture. Never load
    // it from a path on the local server, nor pass unvalidated bytes to the
    // client. Hidden pictures are excluded when the editor builds the layers.
    private static void removeDecorations(JsonNode items, Set<String> omitted) {
        for (var item : items) {
            removeBackground(item.path("commonBackground"), "outerImage", omitted);
            var value = item.path("propValue");
            switch (item.path("component").asText("")) {
                case "Group" -> removeDecorations(value, omitted);
                case "DeTabs" -> {
                    for (var tab : value) removeDecorations(tab.path("componentData"), omitted);
                }
                case "Picture" -> {
                    if (omitted.contains(value.path("url").asText(""))) {
                        ((ObjectNode) item).put("isShow", false).putObject("propValue");
                    }
                }
                default -> { }
            }
        }
    }

    // Some old PNG-named backgrounds are actually WebP. Check only the
    // container signature to discard them. This is never an acceptance test.
    private static boolean unsupportedContainer(String encoded) {
        if (encoded.length() < 16 || !encoded.startsWith("UklGR")) return false;
        byte[] prefix = Base64.getDecoder().decode(encoded.substring(0, 16));
        return prefix.length == 12 && prefix[8] == 'W' && prefix[9] == 'E'
                && prefix[10] == 'B' && prefix[11] == 'P';
    }

    // Legacy exports refer to server files. Translate them to temporary native package references so
    // aborting a turn or comparing several candidates never creates files or overwrites local resources.
    private static MaterialBundle packageImages(String style, String components, String resources,
                                                Map<String, String> files, Set<String> omitted) throws JsonProcessingException {
        var refs = MaterialDocuments.images(style, components);
        if (refs.isEmpty()) return null;
        JsonNode manifest = resources == null || resources.isBlank() ? JSON.createObjectNode() : JSON.readTree(resources);
        if (!manifest.isObject()) throw AiErrors.error("invalid");
        var result = new MaterialBundle();
        for (var ref : refs) {
            if (!ref.matches("/static-resource/[a-zA-Z0-9_-]{1,150}\\.[a-zA-Z]{3,4}"))
                throw AiErrors.error("invalid");
            var image = manifest.path(ref);
            if (image.isMissingNode() || image.isTextual() && unsupportedContainer(image.textValue())) {
                omitted.add(ref);
                continue;
            }
            if (!image.isTextual()) throw AiErrors.error("invalid");
            String name = ref.substring(ref.lastIndexOf('/') + 1);
            var file = new MaterialBundleEntry();
            file.setName(name);
            file.setFormat(name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT));
            file.setReference("material-file://" + (files.size() + 1));
            file.setContent(image.textValue());
            files.put(ref, file.getReference());
            result.getFiles().add(file);
        }
        return result.getFiles().isEmpty() ? null : result;
    }
}
