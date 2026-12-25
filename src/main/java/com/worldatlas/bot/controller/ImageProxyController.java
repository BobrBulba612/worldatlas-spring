package com.worldatlas.bot.controller;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

/**
 * Отдаёт фото из Wikimedia с нашего адреса, чтобы мини-приложение всегда показывало картинку.
 * Разрешены только upload.wikimedia.org и thumb.wikimedia.org: это не открытый прокси.
 */
@RestController
public class ImageProxyController {
    private static final int MAX_BYTES = 5_000_000;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3))
        .followRedirects(HttpClient.Redirect.NORMAL).build();
    private final Cache<String, Picture> cache = Caffeine.newBuilder()
        .maximumWeight(30_000_000)
        .weigher((String key, Picture p) -> p.data().length)
        .expireAfterAccess(1, TimeUnit.HOURS)
        .build();

    private record Picture(byte[] data, String type) {}

    static boolean allowed(URI uri) {
        return "https".equals(uri.getScheme()) && ("upload.wikimedia.org".equals(uri.getHost()) || "thumb.wikimedia.org".equals(uri.getHost()))
            && uri.getUserInfo() == null && uri.getPort() == -1;
    }

    @GetMapping("/api/img")
    public ResponseEntity<byte[]> image(@RequestParam("u") String url) {
        Picture picture = cache.getIfPresent(url);
        if (picture == null) {
            picture = load(url);
            if (picture == null) return ResponseEntity.notFound().build();
            cache.put(url, picture);
        }
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType(picture.type()))
            .cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS).cachePublic())
            .body(picture.data());
    }

    private Picture load(String url) {
        try {
            URI uri = URI.create(url);
            if (!allowed(uri)) return null;
            HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "WorldAtlasBot/1.0 (https://t.me/WorldTimeMap)")
                .build();
            HttpResponse<java.io.InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (java.io.InputStream body = response.body()) {
                String type = response.headers().firstValue("Content-Type").orElse("");
                if (!allowed(response.uri()) || response.statusCode() != 200 || !type.matches("image/(jpeg|png|webp|gif)")) {
                    System.out.println("⚠️ Image proxy: " + response.statusCode() + " " + type + " " + url);
                    return null;
                }
                byte[] data = body.readNBytes(MAX_BYTES + 1);
                return data.length > MAX_BYTES ? null : new Picture(data, type);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            System.out.println("⚠️ Image proxy: " + e.getMessage() + " " + url);
            return null;
        }
    }
}
