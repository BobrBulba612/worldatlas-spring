package com.worldatlas.bot.bot;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

/** Склеивает два фото в одно: под альбомом Telegram не даёт поставить кнопки. */
final class PhotoCollage {
    private static final int WIDTH = 960;
    private static final int HEIGHT = 600;
    private static final int GAP = 8;
    private static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();

    private PhotoCollage() {}

    /** JPEG с двумя фото друг под другом или null, если какое-то фото не загрузилось. */
    static byte[] stack(String topUrl, String bottomUrl) {
        try {
            CompletableFuture<BufferedImage> top = load(topUrl);
            CompletableFuture<BufferedImage> bottom = load(bottomUrl);
            return merge(top.join(), bottom.join());
        } catch (Exception e) {
            return null;
        }
    }

    static byte[] merge(BufferedImage top, BufferedImage bottom) throws java.io.IOException {
        BufferedImage out = new BufferedImage(WIDTH, HEIGHT * 2 + GAP, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = out.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, out.getWidth(), out.getHeight());
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        draw(g, top, 0);
        draw(g, bottom, HEIGHT + GAP);
        g.dispose();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        ImageIO.write(out, "jpg", bytes);
        return bytes.toByteArray();
    }

    /** Заполняет кадр WIDTH x HEIGHT, обрезая лишнее по центру. */
    private static void draw(Graphics2D g, BufferedImage image, int y) {
        double scale = Math.max((double) WIDTH / image.getWidth(), (double) HEIGHT / image.getHeight());
        int w = (int) Math.round(WIDTH / scale);
        int h = (int) Math.round(HEIGHT / scale);
        int x0 = (image.getWidth() - w) / 2;
        int y0 = (image.getHeight() - h) / 2;
        g.drawImage(image, 0, y, WIDTH, y + HEIGHT, x0, y0, x0 + w, y0 + h, null);
    }

    private static CompletableFuture<BufferedImage> load(String url) {
        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
            .timeout(Duration.ofSeconds(5))
            .header("User-Agent", "WorldAtlasBot/1.0 (https://t.me/WorldTimeMap)")
            .build();
        return HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray()).thenApply(response -> {
            try {
                BufferedImage image = response.statusCode() == 200
                    ? ImageIO.read(new ByteArrayInputStream(response.body())) : null;
                if (image == null) throw new IllegalStateException("bad image " + response.statusCode());
                return image;
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}
