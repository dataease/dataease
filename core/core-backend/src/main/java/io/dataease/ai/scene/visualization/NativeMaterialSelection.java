package io.dataease.ai.scene.visualization;

import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.NativeChange;
import io.dataease.api.material.MaterialApi;
import io.dataease.api.material.dto.MaterialQuery;
import io.dataease.api.material.vo.MaterialVO;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import org.springframework.context.i18n.LocaleContextHolder;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;

import static io.dataease.api.ai.conversation.AiVisualizationDtos.UNSAVED_CANVAS;

/** Name and reference travel together in the editor receipt; only the name enters the model. */
final class NativeMaterialSelection {
    private static final Pattern SLOTS = Pattern.compile("/(?:background|mobileSetting/background|propValue/url|propValue/urlList/[0-9]+/url|(?:mCommonBackground|commonBackground|titleBackground/(?:active|inActive))/outerImage)");
    private static final String ROWS = "/propValue/urlList";

    static Function<String,String> inEditorLocale(Function<String,String> lookup) {
        Locale locale = LocaleContextHolder.getLocale();
        return name -> {
            var previous = LocaleContextHolder.getLocaleContext();
            try {
                LocaleContextHolder.setLocale(locale);
                return lookup.apply(name);
            } finally {
                LocaleContextHolder.setLocaleContext(previous);
            }
        };
    }

    static MaterialQuery context(String resource, String type, boolean folder) {
        var query = new MaterialQuery();
        var parent = Pattern.compile(UNSAVED_CANVAS).matcher(resource);
        if (parent.matches()) query.setParentId(Long.valueOf(parent.group(1)));
        else if (folder) query.setParentId(VisualizationCatalog.id(resource));
        else query.setResourceId(VisualizationCatalog.id(resource));
        query.setResourceType(type);
        query.setResourceTable("snapshot");
        return query;
    }

    static String find(MaterialApi materials, String resource, String type, String name) {
        return find(materials, resource, type, name, false);
    }

    static String find(MaterialApi materials, String resource, String type, String name, boolean folder) {
        if (materials == null || !materials.capabilities().isAvailable()) throw invalid();
        var query = context(resource, type, folder);
        query.setAllSources(true);
        query.setKeyword(name);
        String reference = null;
        for (int page = 1; ; page++) {
            var matches = materials.select(page, 100, query);
            for (MaterialVO item : matches.getRecords()) {
                if (!name.equals(item.getName())) continue;
                if (reference != null || item.getId() == null || !("material://" + item.getId()).equals(item.getReference())) throw invalid();
                reference = item.getReference();
            }
            if (page >= matches.getPages() || matches.getRecords().isEmpty()) break;
            if (page >= 20) throw invalid();
        }
        if (reference == null) throw invalid();
        return reference;
    }

    static boolean resolved(Object value) {
        return value instanceof Map<?,?> row && row.keySet().equals(Set.of("materialName","reference")) && row.get("reference") instanceof String ref && ref.matches("material://[1-9][0-9]{0,18}");
    }

    static Object convert(String path, Object value, Function<String,String> selector, boolean toModel) {
        if (SLOTS.matcher(path).matches() && value instanceof Map<?,?> row) return resolve(row, selector, toModel);
        if (!ROWS.equals(path) || !(value instanceof List<?> list)) return value;
        var result = new ArrayList<>();
        for (Object entry : list) {
            if (entry instanceof Map<?,?> row && row.get("url") instanceof Map<?,?> image) {
                var converted = new LinkedHashMap<Object,Object>(row);
                converted.put("url", resolve(image, selector, toModel));
                result.add(converted);
            } else result.add(entry);
        }
        return result;
    }

    private static Object resolve(Map<?,?> row, Function<String,String> selector, boolean toModel) {
        if (!Set.of("materialName","reference").containsAll(row.keySet()) || !(row.get("materialName") instanceof String name) || name.isBlank() || name.length() > 128) throw invalid();
        if (toModel) return Map.of("materialName",name);
        String ref = selector.apply(name);
        if (row.containsKey("reference") && !ref.equals(row.get("reference"))) throw invalid();
        return Map.of("materialName",name,"reference",ref);
    }

    static void verify(List<NativeChange> changes, Function<String,String> selector) {
        var cache = new HashMap<String,String>();
        for (var change : changes) if (change.values() != null) {
            change.values().forEach((path,value) -> convert(path,value,name -> cache.computeIfAbsent(name,selector),false));
        }
    }

    static InvalidAnswer invalid() { return new InvalidAnswer("Choose the exact name of one available image in this canvas's material library."); }
}
