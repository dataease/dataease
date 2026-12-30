package io.dataease.visualization.manage;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.dataease.api.material.MaterialPresetProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Transparent card backgrounds. The same files are usable in the native picker without AI. */
@Component
public final class CardBackgroundPictures implements MaterialPresetProvider {
    private record Drawing(long light, long dark, String path) { }
    private record Catalogue(long categoryId, Map<String, Drawing> pictures) { }

    private static final Catalogue CATALOGUE = load();
    public static final long CATEGORY = CATALOGUE.categoryId();

    private static Catalogue load() {
        try (var input = new ClassPathResource("ai/visualization-card-pictures.json").getInputStream()) {
            return new ObjectMapper().readValue(input, Catalogue.class);
        } catch (IOException invalid) {
            throw new IllegalStateException("Invalid bundled card picture catalogue", invalid);
        }
    }

    public static Map<String, Long> ids(boolean dark) {
        var ids = new LinkedHashMap<String, Long>();
        CATALOGUE.pictures().forEach((key, value) -> ids.put(key, dark ? value.dark() : value.light()));
        return Map.copyOf(ids);
    }

    @Override
    public long categoryId() {
        return CATEGORY;
    }

    @Override
    public String categoryNameKey() {
        return "i18n_card_backgrounds";
    }

    @Override
    public List<Picture> pictures() {
        var result = new ArrayList<Picture>();
        CATALOGUE.pictures().forEach((key, drawing) -> {
            String name = "i18n_card_background_" + key;
            result.add(new Picture(drawing.light(), name + "_light", svg(drawing, false)));
            result.add(new Picture(drawing.dark(), name + "_dark", svg(drawing, true)));
        });
        return List.copyOf(result);
    }

    // Nested viewports keep icons round when the native image fills a long or narrow card.
    private static String svg(Drawing drawing, boolean dark) {
        String color = dark ? "#5AEBDE" : "#078779";
        String content = drawing.path() == null ? accent(dark) : icon(drawing.path());
        return "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"100%\" height=\"100%\" color=\""
                + color + "\">" + content + "</svg>";
    }

    private static String icon(String path) {
        var result = new StringBuilder("""
                <svg x="6%" y="25%" width="13%" height="50%" viewBox="0 0 48 48">
                  <rect x="1" y="1" width="46" height="46" rx="15" fill="currentColor" opacity=".10"/>
                  <path transform="translate(12,12)" d="{path}" fill="none" stroke="currentColor"
                        stroke-width="1.8" stroke-linejoin="round" stroke-linecap="round"/>
                </svg>
                <svg x="71%" y="10%" width="29%" height="90%" viewBox="0 0 174 100"
                     preserveAspectRatio="none" stroke="currentColor" fill="none" opacity=".10">
                """.replace("{path}", path));
        for (int i = 0; i < 10; i++) {
            result.append("<path transform=\"translate(0,").append(5 * i - 28)
                    .append(")\" d=\"M-12 132Q30 60 86 74T195 -12\"/>");
        }
        return result.append("</svg>").toString();
    }

    private static String accent(boolean dark) {
        return dark ? """
                <svg x="82%" width="12%" height="14" viewBox="0 0 82 14" fill="currentColor">
                  <path d="M0 8H45L53 0H58L48 10H0Z" opacity=".28"/>
                  <path d="M55 10L65 0H70L60 10ZM68 10L78 0H82L72 10Z" opacity=".65"/>
                </svg>
                """ : """
                <rect x="0" y="15" width="4" height="19" rx="2" fill="currentColor" opacity=".80"/>
                """;
    }
}
