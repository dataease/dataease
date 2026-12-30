package io.dataease.ai.scene.visualization;

import io.dataease.utils.ImageContentGuard;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;

/**
 * An offline index of reviewed files. No search URL, filename or host is ever derived
 * from a prompt or editor input. Upstream changes require another content review.
 */
enum ReviewedImageSource {
    DAWN("landscape", "0/02/Dawn-landscape-mountains-nature_%2824244127561%29.jpg",
            "www.Pixel.la Free Stock Photos / Ed Gregory", "aa26975796c33c1cd91b4a7288d3eee9a1d3fb2394a0e5bf05593e1584f9c0e4"),
    LAKE("landscape", "4/4a/Lake_in_Rocky_Mountains_from_airplane_38000_feet_up.JPG",
            "Tomwsulcer", "d2d3915a75f9309c9fa5e8369225310be3c003be9a0ac69cba1bec3f6061eb59"),
    NIGHT("city", "b/b7/Hong_Kong_in_the_night_4.jpg",
            "Wilfredo R. Rodriguez H.", "9f8ab000ccecc1f13583da1f9ecd3096f644a7ac2309257ebba1151cbdfbdbf2"),
    DAY("city", "d/d7/Hong-Kong_skyline.JPG",
            "Robster1983", "3db7c3fadbb504d15a4798151c40f1a9a0354e907d4cd52b0eed36d13244df92"),
    HARBOR("harbor", "4/4c/Evening_skyline_Hong_Kong._%2816048556166%29.jpg",
            "Bernard Spragg. NZ", "eb95f306f46f0d11cc5d34602def451a04b2148c05d8bbc6dec26cba0d0adbe3");

    static final String LICENSE = "CC0 1.0";
    static final int LIMIT = 5 * 1024 * 1024;
    final String scene, creator, page;
    private final URI file;
    private final String digest;

    ReviewedImageSource(String scene, String path, String creator, String digest) {
        this.scene = scene;
        this.creator = creator;
        this.file = URI.create("https://upload.wikimedia.org/wikipedia/commons/" + path);
        this.page = "https://commons.wikimedia.org/wiki/File:" + path.substring(path.lastIndexOf('/') + 1);
        this.digest = digest;
    }

    static ReviewedImageSource select(String scene, String key, boolean dark) {
        if (key != null && !key.isBlank()) {
            for (var item : values()) if (item.name().equalsIgnoreCase(key) && item.scene.equals(scene)) return item;
        }
        return switch (scene) {
            case "city" -> dark ? NIGHT : DAY;
            case "landscape" -> DAWN;
            case "harbor" -> HARBOR;
            default -> null;
        };
    }

    private static final class Client {
        static final HttpClient HTTP = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER)
                .connectTimeout(Duration.ofSeconds(3)).build();
    }

    byte[] fetch() throws Exception {
        var request = HttpRequest.newBuilder(file).GET().timeout(Duration.ofSeconds(9))
                .header("User-Agent", "DataEase/3 (https://github.com/dataease/dataease; reviewed material import)")
                .header("Accept", "image/jpeg").build();
        var response = Client.HTTP.sendAsync(request, info -> {
            var headers = info.headers();
            if (info.statusCode() != 200 || !headers.firstValue("Content-Type").orElse("").equalsIgnoreCase("image/jpeg")
                    || headers.firstValueAsLong("Content-Length").orElse(0) > LIMIT
                    || !headers.firstValue("Content-Encoding").orElse("identity").equalsIgnoreCase("identity"))
                throw new IllegalArgumentException("Unexpected image response");
            return new BoundedBody();
        });
        // HttpRequest.timeout can expire before headers but leave a slow response body running.
        try {
            return verifiedCopy(response.get(27, TimeUnit.SECONDS).body());
        } finally {
            if (!response.isDone()) response.cancel(true);
        }
    }

    byte[] verifiedCopy(byte[] bytes) throws Exception {
        if (bytes.length > LIMIT || !digest.equals(HexFormat.of().formatHex(
                MessageDigest.getInstance("SHA-256").digest(bytes)))) throw new IOException("Unreviewed content");
        ImageContentGuard.validateMaterial("source.jpg", bytes);
        // Strip EXIF, including GPS. No external references or original metadata reach the canvas.
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) throw new IOException("Invalid JPEG");
        double scale = Math.min(1, 1600.0 / Math.max(image.getWidth(), image.getHeight()));
        var output = new BufferedImage(Math.max(1, (int) (image.getWidth() * scale)),
                Math.max(1, (int) (image.getHeight() * scale)), BufferedImage.TYPE_INT_RGB);
        var graphics = output.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(image, 0, 0, output.getWidth(), output.getHeight(), null);
        } finally {
            graphics.dispose();
        }
        var buffer = new ByteArrayOutputStream();
        try (var stream = new MemoryCacheImageOutputStream(buffer)) {
            if (!ImageIO.write(output, "jpg", stream)) throw new IOException("Missing JPEG encoder");
        }
        var copy = buffer.toByteArray();
        if (copy.length > 2 * 1024 * 1024) throw new IOException("Large copy");
        ImageContentGuard.validateMaterial("material.jpg", copy);
        return copy;
    }

    /** Enforce the same limit on chunked bodies and on servers that misreport length. */
    static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final HttpResponse.BodySubscriber<byte[]> next = HttpResponse.BodySubscribers.ofByteArray();
        private Flow.Subscription subscription;
        private int remaining = LIMIT;

        @Override public CompletionStage<byte[]> getBody() { return next.getBody(); }
        @Override public void onSubscribe(Flow.Subscription value) {
            subscription = value;
            next.onSubscribe(value);
        }
        @Override public void onNext(List<ByteBuffer> buffers) {
            for (var buffer : buffers) {
                if (buffer.remaining() > remaining) {
                    subscription.cancel();
                    next.onError(new IOException("Large response"));
                    return;
                }
                remaining -= buffer.remaining();
            }
            next.onNext(buffers);
        }
        @Override public void onError(Throwable cause) { next.onError(cause); }
        @Override public void onComplete() { next.onComplete(); }
    }
}
