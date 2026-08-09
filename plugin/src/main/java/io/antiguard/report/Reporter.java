package io.antiguard.report;

import com.google.gson.JsonObject; // paper bundles gson
import io.antiguard.AntiGuardPlugin;
import io.antiguard.config.PluginConfig;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Reports flags to the central AntiGuard API from a background thread.
 *
 * <p>Uses a bounded queue so the main game thread is never blocked by
 * network I/O. If the API is unreachable, flags are dropped (never to
 * crash the server) and a warning is logged once.</p>
 */
public final class Reporter {

    private final AntiGuardPlugin plugin;
    private final PluginConfig cfg;

    private final HttpClient http;
    private final ExecutorService executor;
    private final Deque<String> queue = new ArrayDeque<>();
    private final Object lock = new Object();

    private boolean warned = false;

    public Reporter(AntiGuardPlugin plugin) {
        this.plugin = plugin;
        this.cfg = plugin.configStore();
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.executor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "AntiGuard-Reporter");
            t.setDaemon(true);
            return t;
        });
    }

    /** Queue a flag for reporting. Offline mode + empty URL are no-ops. */
    public void report(String playerUuid, String playerName, String check, String level, String detail) {
        if (cfg.offline() || cfg.apiKey().isEmpty()) return;

        String json = buildJson(playerUuid, playerName, check, level, detail);
        boolean accept;
        synchronized (lock) {
            if (cfg.maxQueueSize() <= 0 || queue.size() < cfg.maxQueueSize()) {
                queue.addLast(json);
                accept = true;
            } else {
                queue.pollFirst(); // drop oldest
                queue.addLast(json);
                accept = true;
            }
        }
        if (accept) {
            executor.submit(this::drain);
        }
    }

    private String buildJson(String uuid, String name, String check, String level, String detail) {
        JsonObject o = new JsonObject();
        o.addProperty("player_uuid", uuid);
        o.addProperty("player_name", name);
        o.addProperty("flag_type", check);
        o.addProperty("level", level);
        o.addProperty("detail", detail);
        o.addProperty("source", plugin.getName() + "/" + plugin.getDescription().getVersion());
        return o.toString();
    }

    /** Pull up to N queued events and POST them as one batch-shaped stream. */
    private void drain() {
        while (true) {
            String item;
            synchronized (lock) {
                if (queue.isEmpty()) return;
                item = queue.pollFirst();
            }
            post(item);
        }
    }

    private void post(String json) {
        String url = cfg.apiUrl().replaceAll("/+$", "") + "/events";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + cfg.apiKey())
                .POST(HttpRequest.BodyPublishers.ofString(json))
                .build();
        try {
            HttpResponse<String> resp = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                if (!warned) {
                    warned = true;
                    plugin.getLogger().warning("AntiGuard API returned HTTP " + resp.statusCode()
                            + " — check url/key. " + resp.body());
                }
            } else if (warned) {
                warned = false;
                plugin.getLogger().info("AntiGuard API OK again.");
            }
        } catch (Exception e) {
            if (!warned) {
                warned = true;
                plugin.getLogger().warning("AntiGuard API unreachable: " + e.getMessage());
            }
        }
    }

    public void shutdown() {
        executor.shutdownNow();
        try {
            executor.awaitTermination(2, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
