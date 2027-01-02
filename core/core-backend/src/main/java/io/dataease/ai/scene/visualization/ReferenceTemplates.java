package io.dataease.ai.scene.visualization;

import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.TemplateRequest;
import io.dataease.api.ai.conversation.AiVisualizationDtos.TemplateScene;
import io.dataease.template.manage.TemplateCenterManage;
import io.dataease.utils.ImageContentGuard;
import org.springframework.stereotype.Component;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Base64;
import java.util.Objects;
import java.util.Set;

/** Resolve the catalogue thumbnail server-side when the market does not allow cross-origin canvas access. */
@Component
final class ReferenceTemplates {
    private static final int LIMIT = 8 * 1024 * 1024;
    private final TemplateCenterManage templates;

    ReferenceTemplates(TemplateCenterManage templates) {
        this.templates = templates;
    }

    TemplateScene load(TemplateRequest request) {
        if (!"market".equals(request.source()) || !request.id().matches("[a-zA-Z0-9_-]{1,96}"))
            throw AiErrors.error("invalid");
        var directory = templates.searchTemplate();
        if (directory == null || directory.getContents() == null) throw AiErrors.error("scope_changed");
        String kind = "dashboard".equals(request.canvasType()) ? "PANEL" : "SCREEN";
        var thumbnail = directory.getContents().stream().filter(item -> request.source().equals(item.getSource())
                        && request.id().equals(item.getId()) && kind.equals(item.getTemplateType())
                        && !Boolean.FALSE.equals(item.getShowFlag()))
                .map(item -> item.getThumbnail()).filter(Objects::nonNull).findFirst()
                .orElseThrow(() -> AiErrors.error("scope_changed"));
        try {
            return preview(fetch(previewUri(directory.getBaseUrl(), thumbnail)));
        } catch (Exception unavailable) {
            throw AiErrors.error("scope_changed");
        }
    }

    static TemplateScene preview(byte[] bytes) throws Exception {
        if (bytes.length == 0 || bytes.length > LIMIT) throw new IOException("Invalid preview size");
        String format = bytes[0] == (byte) 0xff ? "jpeg" : bytes[0] == 'G' ? "gif" : "png";
        try {
            ImageContentGuard.validateMaterial("preview." + format, bytes);
        } catch (ImageContentGuard.InvalidImage rejected) {
            // A reference needs one still. Only the animation-wide pixel budget can be
            // resolved this way. Frame count, first-frame size and format must have passed.
            if (!"gif".equals(format) || rejected.reason() != ImageContentGuard.Failure.ANIMATED_PIXELS)
                throw rejected;
            bytes = firstFrame(bytes);
            format = "png";
            if (bytes.length > LIMIT) throw new IOException("Preview exceeds size limit");
            ImageContentGuard.validateMaterial("preview.png", bytes);
        }
        return new TemplateScene("data:image/" + format + ";base64," + Base64.getEncoder().encodeToString(bytes));
    }

    private static byte[] firstFrame(byte[] gif) throws IOException {
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(gif))) {
            var reader = ImageIO.getImageReadersByFormatName("gif").next();
            try {
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                // Apply the reference reader's single-image budget before allocating pixels.
                if (Math.min(width, height) < 32 || (long) width * height > 32_000_000L)
                    throw new IOException("Invalid preview dimensions");
                var params = reader.getDefaultReadParam();
                int step = Math.ceilDiv(Math.max(width, height), 1920);
                params.setSourceSubsampling(step, step, 0, 0);
                var frame = reader.read(0, params);
                var output = new ByteArrayOutputStream();
                if (!ImageIO.write(frame, "png", output)) throw new IOException("Cannot encode preview");
                return output.toByteArray();
            } finally {
                reader.dispose();
            }
        }
    }

    // Neither the caller nor a catalogue item can choose a host or a redirect target.
    static URI previewUri(String base, String path) {
        if (base == null || path == null || path.length() > 1024) throw new IllegalArgumentException();
        URI origin = URI.create(base);
        URI uri = origin.resolve(path.replace(" ", "%20"));
        if (!Set.of("https", "http").contains(origin.getScheme()) || origin.getHost() == null
                || !origin.getScheme().equals(uri.getScheme()) || !origin.getHost().equalsIgnoreCase(uri.getHost())
                || origin.getPort() != uri.getPort() || uri.getUserInfo() != null || uri.getFragment() != null
                || uri.getQuery() != null || !uri.getPath().matches("(?i)/upload/[^/\\\\%]+\\.(png|jpe?g|gif)"))
            throw new IllegalArgumentException();
        return URI.create(uri.toASCIIString());
    }

    private static byte[] fetch(URI uri) throws IOException {
        var connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(6000);
        connection.setReadTimeout(12000);
        try {
            if (connection.getResponseCode() != 200 || connection.getContentLengthLong() > LIMIT) throw new IOException();
            try (var stream = connection.getInputStream()) {
                var bytes = stream.readNBytes(LIMIT + 1);
                if (bytes.length > LIMIT) throw new IOException();
                return bytes;
            }
        } finally {
            connection.disconnect();
        }
    }
}
