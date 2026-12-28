package io.dataease.ai.scene.visualization;

import com.fasterxml.jackson.databind.JsonNode;
import io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer;
import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.PageDesign;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Plan;
import io.dataease.api.material.MaterialApi;
import io.dataease.visualization.manage.CardBackgroundPictures;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Bind picture roles to selectable materials once per page. The model never supplies an id or path. */
final class CreationCardImages {
    private static final Logger LOG = LoggerFactory.getLogger(CreationCardImages.class);
    private static final Map<String, Long> LIGHT = CardBackgroundPictures.ids(false);
    private static final Map<String, Long> DARK = CardBackgroundPictures.ids(true);
    private static final Set<String> PRESETS = Stream.concat(LIGHT.values().stream(), DARK.values().stream())
            .map(id -> "material://" + id).collect(Collectors.toUnmodifiableSet());
    private final Map<Long, DesignAsset> available;
    private final Map<String, DesignAsset> requested = new HashMap<>();
    private final Map<String, Long> roles;

    CreationCardImages(Map<Long, DesignAsset> available, boolean dark) {
        this.available = available;
        roles = dark ? DARK : LIGHT;
    }

    Map<String, String> names() {
        var names = new LinkedHashMap<String, String>();
        roles.forEach((role, id) -> {
            var asset = available.get(id);
            if (asset != null) names.put(role, asset.materialName());
        });
        return names;
    }

    // The design step sees the same request as content planning. Surface only exact,
    // authorized preset names mentioned by the author, never the entire library.
    void describe(Map<String, Object> context, CreationDesignAgent designer) {
        var mentioned = available.values().stream().map(DesignAsset::materialName)
                .filter(name -> designer.quoted(name, 128)).distinct().sorted().toList();
        if (!mentioned.isEmpty()) context.put("namedCardPictures", mentioned);
    }

    // The stable ids only classify assets. They never grant access to an image.
    static Map<Long, DesignAsset> select(MaterialApi api, String resource, String type, boolean folder) {
        if (api == null) return Map.of();
        try {
            if (!api.capabilities().isAvailable()) return Map.of();
            var query = NativeMaterialSelection.context(resource, type, folder);
            query.setPreset(true);
            query.setCategoryId(CardBackgroundPictures.CATEGORY);
            var result = new HashMap<Long, DesignAsset>();
            for (var item : api.select(1, 100, query).getRecords()) {
                var id = item.getId();
                if (id == null || !item.isPreset() || !Objects.equals(query.getCategoryId(), item.getCategoryId())
                        || !(LIGHT.containsValue(id) || DARK.containsValue(id)) || !"svg".equals(item.getFormat())
                        || !("material://" + id).equals(item.getReference())
                        || item.getName() == null || item.getName().isBlank()) continue;
                result.put(id, new DesignAsset(item.getName(), item.getReference()));
            }
            return Map.copyOf(result);
        } catch (RuntimeException unavailable) {
            LOG.debug("Optional card backgrounds unavailable ({})", unavailable.getClass().getSimpleName());
            return Map.of();
        }
    }

    void request(Plan plan, JsonNode names, CreationDesignAgent designer, Function<String, String> resolve) {
        if (!names.isObject()) return;
        var cache = new HashMap<String, DesignAsset>();
        for (var chart : plan.charts()) {
            if (requested.containsKey(chart.key())) continue;
            String name = names.path(chart.key()).textValue();
            if (!designer.quoted(name, 128)) continue;
            if (!cache.containsKey(name)) {
                try {
                    cache.put(name, new DesignAsset(name, resolve.apply(name)));
                } catch (InvalidAnswer unavailable) {
                    // Do not substitute a different picture for an ambiguous or unavailable named file.
                    cache.put(name, null);
                }
            }
            requested.put(chart.key(), cache.get(name));
        }
    }

    Plan bind(Plan plan, PageDesign previous) {
        var design = plan.design();
        if (design == null) return plan;
        boolean decorate = !"plain".equals(design.pattern()) && design.intensity() > 0;
        var pictures = new LinkedHashMap<String, DesignAsset>();
        for (var chart : plan.charts()) {
            if (chart.slot() != null && chart.slot().overlay() != null) continue;
            String key = chart.key();
            if ("indicator".equals(chart.type()) && design.effects() != null
                    && "clean".equals(design.effects().metrics())) continue;
            DesignAsset image = requested.get(key);
            if (decorate && !requested.containsKey(key)) {
                boolean metric = "indicator".equals(chart.type());
                String role = metric ? design.marks().getOrDefault(key, "pulse") : "accent";
                if (roles.containsKey(role)) image = available.get(roles.get(role));
                if (previous != null && Objects.equals(previous.marks().get(key), design.marks().get(key))) {
                    var old = previous.cardImages().get(key);
                    // Preserve an explicitly selected picture, even if it is a preset for a
                    // different role. Automatic pictures may follow a light/dark theme change.
                    if (old != null && !isRole(old, role)) image = old;
                }
            }
            if (image != null) pictures.put(key, image);
        }
        if (pictures.equals(design.cardImages())) return plan;
        return plan.withDesign(new PageDesign(design.version(), design.pattern(), design.composition(),
                design.intensity(), design.accent(), design.caption(), design.marks(), design.asset(),
                design.palettePattern(), pictures, design.effects()));
    }

    private static boolean isRole(DesignAsset image, String role) {
        return LIGHT.containsKey(role) && (image.reference().equals("material://" + LIGHT.get(role))
                || image.reference().equals("material://" + DARK.get(role)));
    }

    static void verify(PageDesign design, Map<Long, DesignAsset> selectable, Function<String, String> resolve) {
        for (var image : Set.copyOf(design.cardImages().values())) {
            if (PRESETS.contains(image.reference())) {
                if (!selectable.containsValue(image)) throw NativeMaterialSelection.invalid();
            } else if (!image.reference().equals(resolve.apply(image.materialName()))) {
                throw NativeMaterialSelection.invalid();
            }
        }
    }
}
