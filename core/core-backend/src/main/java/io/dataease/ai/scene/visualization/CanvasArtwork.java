package io.dataease.ai.scene.visualization;

import io.dataease.api.ai.conversation.AiVisualizationDtos.DesignAsset;
import io.dataease.utils.FileUtils;
import io.dataease.utils.ImageContentGuard;
import io.dataease.utils.StaticResourceUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Generated images belong to the native canvas, just like a local picture.
 * The model never chooses a path, URL or material id. A matching file name alone
 * is not a receipt: the caller must also compare the delivered plan on apply.
 */
@Component
final class CanvasArtwork {
    private static final String PREFIX = "/static-resource/";
    private static final Pattern REFERENCE = Pattern.compile(
            "/static-resource/ai-art-(?:panorama|banner|picture|background|scene)-[0-9a-f]{32}\\.(?:svg|jpg|png)");
    private final Path root;

    CanvasArtwork(@Value("${dataease.path.static-resource:/opt/dataease3.0/data/static-resource/}") String directory) {
        root = Path.of(directory).toAbsolutePath().normalize();
    }

    static boolean generated(DesignAsset asset) {
        return asset != null && asset.reference() != null && REFERENCE.matcher(asset.reference()).matches();
    }

    boolean exists(DesignAsset asset) {
        if (!generated(asset)) return false;
        try {
            var file = StaticResourceUtils.resolveResourcePath(root, asset.reference().substring(PREFIX.length()));
            return Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS) && Files.size(file) > 0;
        } catch (java.io.IOException missing) {
            return false;
        }
    }

    /** Reuse only identical generated artwork. A reference image is never written to the resource directory. */
    synchronized String reference(String extension, byte[] bytes) {
        if (!Set.of("svg", "jpg", "png").contains(extension)) throw new IllegalArgumentException("Unsupported artwork");
        try {
            String hash = java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256").digest(bytes), 0, 16);
            String name = "ai-art-picture-" + hash + "." + extension;
            ImageContentGuard.validateMaterial(name, bytes);
            FileUtils.createIfAbsent(root);
            Path path = StaticResourceUtils.resolveResourcePath(root, name);
            if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) {
                Files.write(path, bytes, StandardOpenOption.CREATE_NEW, LinkOption.NOFOLLOW_LINKS);
            } else if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) != bytes.length) {
                throw new java.io.IOException("Invalid artwork reference");
            }
            return PREFIX + name;
        } catch (Exception failed) {
            throw new IllegalStateException("Cannot store reference decoration", failed);
        }
    }

    DesignAsset save(String label, IllustrationSvg.Format placement, String extension, byte[] bytes) {
        if (!Set.of("svg", "jpg", "png").contains(extension)) throw new IllegalArgumentException("Unsupported artwork");
        String file = "ai-art-" + placement.placement() + "-"
                + UUID.randomUUID().toString().replace("-", "") + "." + extension;
        try {
            ImageContentGuard.validateMaterial(file, bytes);
            FileUtils.createIfAbsent(root);
            var path = StaticResourceUtils.resolveResourcePath(root, file);
            Files.write(path, bytes, StandardOpenOption.CREATE_NEW, LinkOption.NOFOLLOW_LINKS);
            return new DesignAsset(label, PREFIX + file);
        } catch (Exception failed) {
            throw new IllegalStateException("Cannot create canvas artwork", failed);
        }
    }
}
