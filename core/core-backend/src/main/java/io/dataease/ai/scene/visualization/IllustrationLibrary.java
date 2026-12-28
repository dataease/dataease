package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.api.ai.conversation.AiVisualizationDtos.Illustration;
import io.dataease.api.ai.conversation.AiVisualizationDtos.IllustrationRequest;
import io.dataease.api.material.MaterialApi;
import io.dataease.api.material.dto.MaterialCategoryRequest;
import io.dataease.api.material.vo.MaterialVO;
import io.dataease.i18n.Translator;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.LinkedHashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static io.dataease.ai.scene.visualization.IllustrationSvg.Format;

/** Only the selector of this particular editor can supply candidates. No image bytes enter the prompt. */
final class IllustrationLibrary {
    private final MaterialApi api;
    private final String resource;
    private final String type;
    private final boolean folder;
    private final boolean writable;
    private Long category;
    private IllustrationArchive archive;

    IllustrationLibrary withArchive(IllustrationArchive store) {
        this.archive = store;
        return this;
    }

    Illustration describe(Illustration offer) {
        return archive == null ? offer : archive.describe(offer);
    }

    boolean online() {
        return archive != null && archive.online();
    }

    IllustrationArchive.Drawing original(DesignAsset asset) {
        return archive != null && asset.equals(named(asset.materialName())) ? archive.drawing(asset) : null;
    }


    private IllustrationLibrary(MaterialApi api, String resource, String type, boolean folder, boolean writable) {
        this.api = api;
        this.resource = resource;
        this.type = type;
        this.folder = folder;
        this.writable = writable;
    }

    static IllustrationLibrary open(MaterialApi api, String resource, String type, boolean folder) {
        if (api == null) return null;
        var capability = api.capabilities();
        if (capability == null || !capability.isAvailable()) return null;
        return new IllustrationLibrary(api, resource, type, folder, capability.isManage());
    }

    boolean writable() { return writable; }

    DesignAsset named(String name) {
        return new DesignAsset(name, NativeMaterialSelection.find(api, resource, type, name, folder));
    }

    // Resolve the exact name first. Only a verified drawing can supply the
    // original theme, proportions and compatible alternatives for quick swaps.
    Illustration reuse(String name, String placement, String target, String hint, boolean dark) {
        var asset = named(name);
        var original = archive == null ? null : archive.drawing(asset);
        var choices = new ArrayList<DesignAsset>();
        choices.add(asset);
        String scene = IllustrationSpec.SCENES.contains(hint) ? hint : "geometry";
        if (original != null) {
            scene = original.spec().scene();
            dark = original.dark();
            int end = name.indexOf(" · " + tag(scene, original.format(), dark));
            String subject = end > 0 && "custom".equals(scene) ? name.substring(0, end) : null;
            find(scene, original.format(), dark, subject).stream()
                    .filter(other -> !asset.equals(other)).limit(2).forEach(choices::add);
        }
        return new Illustration(placement, target, scene, dark, false, List.copyOf(choices), 1);
    }

    private static String tag(String scene, Format format, boolean dark) {
        // The stable, language-independent tag is only a search hint. Resolve each
        // candidate with the same material permissions as a manual selection.
        return "AI-" + scene + "-" + format.name().charAt(0) + (format == Format.BACKGROUND ? "G" : "")
                + (dark ? "D" : "L") + "-";
    }

    private static String subject(String scene, String keyword) {
        if (!"custom".equals(scene) || keyword == null || keyword.equals(Translator.get("i18n_ai_art_custom"))) return null;
        return keyword.matches("[\\p{IsHan}]{1,12}|[a-zA-Z]{2,20}") ? keyword : null;
    }

    List<DesignAsset> find(String scene, Format format, boolean dark, String term) {
        var result = new LinkedHashMap<String, DesignAsset>();
        var query = NativeMaterialSelection.context(resource, type, folder);
        query.setAllSources(true);
        if (term != null && !term.isBlank() && term.length() <= 20 && term.chars().noneMatch(Character::isISOControl)) {
            // Search by the model's visual subject locally. Private library names are never sent out.
            query.setKeyword(term);
            for (var item : api.select(1, 24, query).getRecords()) {
                if (result.size() == 3) break;
                String name = item.getName();
                if (!candidate(item) || name.contains("AI-") || !name.toLowerCase(Locale.ROOT).contains(term.toLowerCase(Locale.ROOT)))
                    continue;
                if (format != Format.PICTURE && !name.matches("(?iu).*(插画|插畫|背景|页头|頁頭|横幅|橫幅|background|illustration|banner).*")) continue;
                if (dark ? name.matches("(?iu).*(浅色|淺色|light).*") : name.matches("(?iu).*(夜景|深色|暗色|dark|night).*")) continue;
                add(result, item);
            }
        }
        String subject = subject(scene, term);
        if ((!"custom".equals(scene) || subject != null) && result.size() < 3) {
            String key = (subject == null ? "" : subject + " · ") + tag(scene, format, dark);
            query.setKeyword(key);
            query.setFormat("svg");
            for (var item : api.select(1, 12, query).getRecords()) {
                if (result.size() == 3) break;
                if (candidate(item) && item.getName().contains(key)) add(result, item);
            }
        }
        return List.copyOf(result.values());
    }

    List<DesignAsset> candidates(String scene, Format format, boolean dark, String term, IllustrationRequest request) {
        var matches = find(scene, format, dark, term);
        if (matches.isEmpty() || archive == null) return matches;
        var reference = request == null ? null : request.referenceColors();
        var preference = request == null ? null : request.preference();
        var colors = reference != null ? reference : preference == null ? null : preference.palette();
        if (matches.size() == 1 && colors == null) return matches;
        return archive.rank(matches, colors, reference != null);
    }

    private void add(LinkedHashMap<String, DesignAsset> result, MaterialVO item) {
        try {
            var asset = named(item.getName());
            if (item.getReference().equals(asset.reference())) result.put(asset.reference(), asset);
        } catch (io.dataease.ai.engine.conversation.AiConversationScene.InvalidAnswer ambiguous) {
            // Duplicate or moved names cannot be used as stable choices.
        }
    }

    private static boolean candidate(MaterialVO item) {
        return item.getId() != null && item.getId() > 0 && ("material://" + item.getId()).equals(item.getReference())
                && item.getName() != null && !item.getName().isBlank() && item.getName().length() <= 128
                && item.getFormat() != null && Set.of("png", "jpg", "jpeg", "svg").contains(item.getFormat().toLowerCase(Locale.ROOT))
                && item.getSize() <= 2L * 1024 * 1024;
    }

    DesignAsset store(IllustrationSpec drawing, Format format, boolean dark, String keyword) {
        if (!writable) throw new IllegalStateException("Material upload unavailable");
        return store(new IllustrationArchive.Drawing(drawing.defaults(dark), format, dark, ThreadLocalRandom.current().nextLong()), keyword);
    }

    DesignAsset store(IllustrationArchive.Drawing recipe, String keyword) {
        if (!writable) throw new IllegalStateException("Material upload unavailable");
        var drawing = recipe.spec();
        byte[] bytes = recipe.render();
        String subject = subject(drawing.scene(), keyword);
        String label = subject == null ? Translator.get("i18n_ai_art_" + drawing.scene()) : subject;
        String name = label + " · " + tag(drawing.scene(), recipe.format(), recipe.dark())
                + UUID.randomUUID().toString().substring(0, 8);
        return archive == null ? upload(name, bytes, false) : archive.record(() -> upload(name, bytes, false), recipe, null);
    }

    /** Use the local authorized copy first, even after disabling online imports. A name alone is not proof of origin. */
    DesignAsset reviewed(ReviewedImageSource source) throws Exception {
        if (archive == null || source == null) return null;
        String key = "CC0-" + source.name() + "-";
        var query = NativeMaterialSelection.context(resource, type, folder);
        query.setAllSources(true);
        query.setKeyword(key);
        var matches = new LinkedHashMap<String, DesignAsset>();
        for (var item : api.select(1, 12, query).getRecords()) {
            if (candidate(item) && item.getName().contains(key)) add(matches, item);
        }
        if (!matches.isEmpty()) {
            var details = archive.describe(new Illustration("picture", null, source.scene, false,
                    false, List.copyOf(matches.values()))).details();
            for (var asset : matches.values()) {
                var entry = details == null ? null : details.get(asset.reference());
                if (entry != null && source.page.equals(entry.source())) return asset;
            }
        }
        if (!writable || !online()) return null;
        var bytes = source.fetch();
        var name = Translator.get("i18n_ai_art_" + source.scene) + " · " + key
                + UUID.randomUUID().toString().substring(0, 8);
        return archive.record(() -> upload(name, bytes, true), null, source);
    }

    private DesignAsset upload(String name, byte[] bytes, boolean photo) {
        if (category == null) category = category();
        var saved = api.upload(new Artwork(bytes, photo), category, name);
        if (!candidate(saved) || !name.equals(saved.getName())) throw NativeMaterialSelection.invalid();
        return new DesignAsset(saved.getName(), saved.getReference());
    }

    private Long category() {
        String name = Translator.get("i18n_ai_art_folder");
        var query = NativeMaterialSelection.context(resource, type, folder);
        query.setManagement(true);
        for (int attempt = 0; attempt < 2; attempt++) {
            for (var entry : api.categories(query)) {
                if (entry.getId() != null && entry.getId() > 0 && name.equals(entry.getName())) return entry.getId();
            }
            if (attempt == 0) {
                var create = new MaterialCategoryRequest();
                create.setName(name);
                api.saveCategory(create);
            }
        }
        throw new IllegalStateException("Material category unavailable");
    }

    /** Use the regular upload service, which enforces manage permission, size, SVG policy and material audit. */
    private record Artwork(byte[] content, boolean photo) implements MultipartFile {
        @Override public String getName() { return "file"; }
        @Override public String getOriginalFilename() { return photo ? "commons.jpg" : "illustration.svg"; }
        @Override public String getContentType() { return photo ? "image/jpeg" : "image/svg+xml"; }
        @Override public boolean isEmpty() { return content.length == 0; }
        @Override public long getSize() { return content.length; }
        @Override public byte[] getBytes() { return content.clone(); }
        @Override public InputStream getInputStream() { return new ByteArrayInputStream(content); }
        @Override public void transferTo(File file) throws IOException { Files.write(file.toPath(), content); }
    }
}
