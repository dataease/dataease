package io.dataease.ai.engine.runtime;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.common.cache.Cache;
import com.google.common.cache.CacheBuilder;
import io.dataease.ai.engine.runtime.AiRuntimeManage.ModelSnapshot;
import io.dataease.ai.support.AiErrors;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ReviewAccess;
import io.dataease.api.ai.conversation.AiVisualizationDtos.ReviewThumbnail;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.ai.openai.api.ResponseFormat;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Font;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/** Node-local like the editor session. A probe never sees a canvas. A ticket cannot select a model. */
final class AiReviewImages {
    record Scope(Long actor, Long organization, Long proxy, String deployment, ModelSnapshot model,
                 String resource, String canvasType, String draftRevision, boolean original) { }
    private record Grant(Scope scope, String execution) { }
    private record Pending(Scope scope, String execution, Image image, boolean reference) { }
    private record Capability(boolean verified, long expires) { }

    enum Availability {
        VERIFIED, UNCONFIRMED, PROBING;

        static Availability of(boolean verified) {
            return verified ? VERIFIED : UNCONFIRMED;
        }
    }

    private final Cache<ModelSnapshot, Capability> capabilities = CacheBuilder.newBuilder()
            .maximumSize(256).expireAfterWrite(6, TimeUnit.HOURS).build();
    // A slow model may take longer than a fixed cache lease. The owner
    // releases this marker in finally, including on timeout and cancellation.
    private final Set<ModelSnapshot> testing = ConcurrentHashMap.newKeySet();
    private final Cache<String, Grant> grants = CacheBuilder.newBuilder()
            .maximumSize(512).expireAfterWrite(30, TimeUnit.SECONDS).build();
    // Bound both the number of outstanding captures (64) and their total encoded size.
    private final Cache<String, Pending> images = CacheBuilder.newBuilder()
            .maximumWeight(32 * 1024 * 1024)
            .weigher((String id, Pending pending) -> Math.max(512 * 1024, pending.image().png.length))
            .expireAfterWrite(30, TimeUnit.SECONDS).build();

    private static final Set<String> ACCESS_FAILURES = Set.of("forbidden", "cancelled", "scope_changed", "organization_disabled", "disabled");

    // Also release abandoned thumbnails when there is no further cache traffic.
    void cleanUp() {
        grants.cleanUp();
        images.cleanUp();
    }

    ReviewAccess negotiate(Scope scope, String execution, Supplier<AiRuntimeManage.Streaming> create, Probe probe, ObjectMapper json) {
        long started = System.currentTimeMillis();
        var call = new java.util.concurrent.atomic.AtomicReference<AiRuntimeManage.Streaming>();
        Availability status;
        try {
            status = availability(scope.model(), () -> {
                try (var stream = create.get()) {
                    call.set(stream);
                    try {
                        if (!scope.model().equals(stream.model())) throw AiErrors.error("scope_changed");
                        boolean supported = testImage(stream, probe, json);
                        stream.verifyDelivery();
                        stream.finishAudit("COMPLETED");
                        return supported;
                    } catch (RuntimeException failure) {
                        stream.finishAudit("FAILED", null, AiErrors.code(failure), null);
                        throw failure;
                    }
                }
            });
        } catch (AiErrors.Failure failure) {
            if (ACCESS_FAILURES.contains(failure.safeCode())) throw failure;
            status = Availability.UNCONFIRMED;
        }
        var enabled = status == Availability.VERIFIED;
        var attempt = call.get();
        var usage = attempt == null ? null : attempt.recovery().usage();
        boolean sent = usage != null && usage.modelRequests() != 0;
        return new ReviewAccess(status.name(), enabled ? grant(scope, execution) : null,
                null, sent ? attempt.executionId() : null,
                sent ? usage.finish(Math.max(0L, System.currentTimeMillis() - started)) : null,
                enabled && scope.original());
    }

    private boolean testImage(AiRuntimeManage.Streaming stream, Probe probe, ObjectMapper json) {
        var ticket = stream.admitForeground();
        var audit = stream.recovery().audit();
        if (audit != null) audit.acceptForeground(ticket);
        // Optional work never waits behind a busy foreground queue.
        if (!ticket.tryStart()) throw AiErrors.error("concurrency");
        if (audit != null) audit.startForeground(ticket);
        // Use the admitted foreground deadline and the transport's configured
        // model idle limit. No capture or ticket exists during this probe.
        long deadline = stream.deadline();
        var reply = new StringBuilder();
        var completed = new CompletableFuture<Boolean>();
        try {
            stream.start(probe.image(), deadline, ticket::check, text -> {
                if (reply.length() + text.length() > 256) throw AiErrors.error("response_invalid");
                reply.append(text);
            }, () -> completed.complete(probe.matches(json, reply.toString())), completed::completeExceptionally);
            return completed.get(Math.max(1L, deadline - System.currentTimeMillis()), TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            throw AiErrors.error("cancelled");
        } catch (ExecutionException failed) {
            if (failed.getCause() instanceof AiErrors.Failure known) throw known;
            throw AiErrors.error("upstream_failed");
        } catch (TimeoutException expired) {
            throw AiErrors.error("execution_timeout");
        }
    }

    /** Give concurrent readers a chance to recheck the result without blocking a servlet
     * thread, running another model call or sharing the first reader's grant. */
    Availability availability(ModelSnapshot model, Supplier<Boolean> probe) {
        var known = capabilities.getIfPresent(model);
        if (known != null && System.nanoTime() < known.expires()) return Availability.of(known.verified());
        if (!testing.add(model)) return Availability.PROBING;
        try {
            known = capabilities.getIfPresent(model);
            if (known != null && System.nanoTime() < known.expires()) return Availability.of(known.verified());
            boolean verified = probe.get();
            capabilities.put(model, new Capability(verified, System.nanoTime()
                    + (verified ? TimeUnit.HOURS.toNanos(6) : TimeUnit.MINUTES.toNanos(30))));
            return Availability.of(verified);
        } catch (RuntimeException unavailable) {
            String code = AiErrors.code(unavailable);
            if ("provider_rejected".equals(code)) {
                capabilities.put(model, new Capability(false, System.nanoTime() + TimeUnit.MINUTES.toNanos(30)));
            } else if (!ACCESS_FAILURES.contains(code) && !"concurrency".equals(code)) {
                coolDown(model);
            }
            throw unavailable;
        } finally {
            testing.remove(model);
        }
    }

    void coolDown(ModelSnapshot model) {
        capabilities.put(model, new Capability(false, System.nanoTime() + TimeUnit.MINUTES.toNanos(2)));
    }

    String grant(Scope scope, String execution) {
        String ticket = UUID.randomUUID().toString();
        grants.put(ticket, new Grant(scope, execution));
        return ticket;
    }

    ReviewAccess stage(Scope scope, String execution, ReviewThumbnail thumbnail) {
        if (!grants.asMap().remove(thumbnail.ticket(), new Grant(scope, execution))) throw AiErrors.error("scope_changed");
        int w = thumbnail.width(), h = thumbnail.height();
        byte[] pixels = thumbnail.pixels();
        if (thumbnail.original() != scope.original() || thumbnail.reference() && (!scope.original() || thumbnail.detail() != null))
            throw AiErrors.error("scope_changed");
        int maxEdge = scope.original() ? 1280 : 384;
        int maxPixels = scope.original() ? 960_000 : 65_536;
        var raster = raster(w, h, pixels, maxEdge, maxPixels);
        var detail = thumbnail.detail();
        if (detail != null) {
            if (!scope.original()) throw AiErrors.error("scope_changed");
            var crop = raster(detail.width(), detail.height(), detail.pixels(), 1024, 393_216);
            raster = Image.stack(raster, crop, 6, Color.DARK_GRAY);
        }
        String id = UUID.randomUUID().toString();
        images.put(id, new Pending(scope, execution, new Image(raster, scope.original() ? Image.ORIGINAL : "masked-preview"), thumbnail.reference()));
        return new ReviewAccess("READY", null, id, null, null);
    }

    private static BufferedImage raster(int w, int h, byte[] pixels, int maxEdge, int maxPixels) {
        if (w < 32 || w > maxEdge || h < 32 || h > maxEdge || w * h > maxPixels
                || pixels == null || pixels.length != w * h * 2) throw AiErrors.error("invalid");
        // Reconstruct only pixels. Never decode an uploaded image, use an external URL or forward metadata.
        var raster = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < w * h; i++) {
            int rgb = Byte.toUnsignedInt(pixels[2 * i]) << 8 | Byte.toUnsignedInt(pixels[2 * i + 1]);
            int r = (rgb >> 11) * 255 / 31, g = ((rgb >> 5) & 63) * 255 / 63, b = (rgb & 31) * 255 / 31;
            raster.setRGB(i % w, i / w, r << 16 | g << 8 | b);
        }
        return raster;
    }

    Image take(Scope scope, String id) {
        return consume(scope, id).image();
    }

    Image compare(Scope scope, String beforeId, String afterId) {
        var before = consume(scope, beforeId);
        var after = consume(scope, afterId);
        if (!before.execution().equals(after.execution())) throw AiErrors.error("scope_changed");
        return Image.comparison(before.image(), after.image());
    }

    Image againstReference(Scope scope, String targetId, String beforeId, String currentId) {
        if (!scope.original()) throw AiErrors.error("scope_changed");
        var target = consume(scope, targetId, true);
        var current = consume(scope, currentId);
        if (!target.execution().equals(current.execution())) throw AiErrors.error("scope_changed");
        if (beforeId == null) return Image.comparison(target.image(), current.image());
        var before = consume(scope, beforeId);
        if (!target.execution().equals(before.execution())) throw AiErrors.error("scope_changed");
        return Image.comparison(target.image(), Image.comparison(before.image(), current.image()), true);
    }

    private Pending consume(Scope scope, String id) {
        return consume(scope, id, false);
    }

    private Pending consume(Scope scope, String id, boolean reference) {
        var pending = images.getIfPresent(id);
        if (pending == null || reference != pending.reference() || !scope.equals(pending.scope()) || !images.asMap().remove(id, pending))
            throw AiErrors.error("scope_changed");
        return pending;
    }

    /** Random digits are present only in the bitmap. A gateway accepting but ignoring media must not pass. */
    static final class Probe {
        private static final SecureRandom RANDOM = new SecureRandom();
        private final String digits = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));

        Prompt prompt() {
            var options = OpenAiChatOptions.builder().internalToolExecutionEnabled(false)
                    .responseFormat(ResponseFormat.builder().type(ResponseFormat.Type.JSON_OBJECT).build()).build();
            return new Prompt("读取附图中的六位数字，按从左到右的顺序保留前导零。只返回 JSON 对象，唯一字段 digits 为字符串。无法读图时返回空字符串。", options);
        }

        Image image() {
            var raster = new BufferedImage(280, 80, BufferedImage.TYPE_INT_RGB);
            var graphics = raster.createGraphics();
            try {
                graphics.setColor(Color.WHITE);
                graphics.fillRect(0, 0, raster.getWidth(), raster.getHeight());
                graphics.setColor(Color.BLACK);
                graphics.setFont(new Font(Font.MONOSPACED, Font.BOLD, 52));
                graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                for (int i = 0; i < digits.length(); i++) graphics.drawString(digits.substring(i, i + 1), 15 + i * 43, 59);
            } finally {
                graphics.dispose();
            }
            return new Image(raster, "vision-probe");
        }

        boolean matches(ObjectMapper json, String reply) {
            try (var parser = json.getFactory().createParser(reply)) {
                parser.enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
                JsonNode value = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(parser);
                return value != null && value.isObject() && value.size() == 1 && digits.equals(value.path("digits").textValue());
            } catch (IOException malformed) {
                return false;
            }
        }
    }

    /** No image URI ever enters a prompt, application proof, conversation event or audit request. */
    static final class Image {
        private static final String ORIGINAL = "canvas-preview";
        private final byte[] png;
        final String kind;

        private Image(BufferedImage raster, String kind) {
            this.kind = kind;
            var bytes = new ByteArrayOutputStream();
            try (var memory = new MemoryCacheImageOutputStream(bytes)) {
                if (!ImageIO.write(raster, "png", memory)) throw AiErrors.error("invalid");
            } catch (IOException unavailable) {
                throw AiErrors.error("invalid");
            }
            png = bytes.toByteArray();
        }

        private static BufferedImage stack(BufferedImage a, BufferedImage b, int gap, Color background) {
            int width = Math.max(a.getWidth(), b.getWidth());
            var pair = new BufferedImage(width, a.getHeight() + gap + b.getHeight(), BufferedImage.TYPE_INT_RGB);
            var pen = pair.createGraphics();
            try {
                pen.setColor(background);
                pen.fillRect(0, 0, width, pair.getHeight());
                pen.drawImage(a, (width - a.getWidth()) / 2, 0, null);
                pen.drawImage(b, (width - b.getWidth()) / 2, a.getHeight() + gap, null);
            } finally {
                pen.dispose();
            }
            return pair;
        }

        // Keep a single image part for gateways which only accept one image per turn.
        // Both images have bounded dimensions and come from the same authorized execution.
        private static Image comparison(Image before, Image after) {
            return comparison(before, after, false);
        }

        private static Image comparison(Image before, Image after, boolean reference) {
            if (reference ? !before.original() || !after.original() : !before.kind.equals(after.kind))
                throw AiErrors.error("scope_changed");
            try {
                // ImageIO.read(ImageInputStream) closes the stream after decoding. Supplying the
                // memory-backed stream explicitly keeps screenshots out of the JVM's disk cache.
                var a = ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(before.png)));
                var b = ImageIO.read(new MemoryCacheImageInputStream(new ByteArrayInputStream(after.png)));
                if (a == null || b == null) throw AiErrors.error("invalid");
                return new Image(stack(a, b, 16, Color.GRAY), before.kind + (reference ? "-triple" : "-pair"));
            } catch (IOException unreadable) {
                throw AiErrors.error("invalid");
            }
        }

        boolean original() { return ORIGINAL.equals(kind) || (ORIGINAL + "-pair").equals(kind) || (ORIGINAL + "-triple").equals(kind); }

        byte[] attach(ObjectMapper json, byte[] request) throws IOException {
            var body = json.readTree(request);
            var messages = body.path("messages");
            var user = messages.path(messages.size() - 1);
            if (!(user instanceof com.fasterxml.jackson.databind.node.ObjectNode message)
                    || !"user".equals(message.path("role").textValue()) || !message.path("content").isTextual())
                throw AiErrors.error("invalid");
            String text = message.path("content").textValue();
            var parts = message.putArray("content");
            parts.addObject().put("type", "text").put("text", text);
            parts.addObject().put("type", "image_url").putObject("image_url")
                    .put("url", "data:image/png;base64," + Base64.getEncoder().encodeToString(png));
            return json.writeValueAsBytes(body);
        }
    }
}
