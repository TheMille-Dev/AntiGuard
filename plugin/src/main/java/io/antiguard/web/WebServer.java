package io.antiguard.web;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.antiguard.AntiGuardPlugin;
import io.antiguard.config.PluginConfig;
import io.antiguard.db.Database;
import io.antiguard.db.Flag;
import io.antiguard.db.Ban;
import io.antiguard.db.Kick;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * Embedded web server + dashboard.
 *
 * <p>Runs on the bound host/port from config.yml (default 127.0.0.1:8080)
 * using the JVM's built-in {@link HttpServer}, so no extra web dependency
 * is shaded into the jar. Serves a static dashboard UI and a small REST
 * API to view flags/bans/kicks and tweak detection thresholds live.</p>
 */
public final class WebServer {

    private final AntiGuardPlugin plugin;
    private final PluginConfig cfg;
    private final Database db;
    private final Gson gson = new Gson();

    private HttpServer server;

    public WebServer(AntiGuardPlugin plugin, Database db) {
        this.plugin = plugin;
        this.cfg = plugin.configStore();
        this.db = db;
    }

    public void start() throws IOException {
        InetSocketAddress addr = new InetSocketAddress(cfg.webHost(), cfg.webPort());
        server = HttpServer.create(addr, 0);
        server.createContext("/", this::dispatch);
        server.setExecutor(null); // default executor
        server.start();
        plugin.getLogger().info("AntiGuard web UI listening on http://" + cfg.webHost() + ":" + cfg.webPort());
    }

    public void stop() {
        if (server != null) server.stop(0);
    }

    private void dispatch(HttpExchange ex) throws IOException {
        try {
            String path = ex.getRequestURI().getPath();
            String method = ex.getRequestMethod();

            if ("/".equals(path)) { serveDashboard(ex); return; }
            if (path.startsWith("/api/")) { handleApi(ex, path, method); return; }
            send(ex, 404, "{\"error\":\"not found\"}", "application/json");
        } catch (Exception e) {
            plugin.getLogger().warning("Web error: " + e.getMessage());
            send(ex, 500, "{\"error\":\"internal\"}", "application/json");
        }
    }

    // ----- Dashboard -----
    private void serveDashboard(HttpExchange ex) throws IOException {
        String html = loadResource("/web/index.html");
        if (html == null) { send(ex, 500, "dashboard not bundled", "text/plain"); return; }
        send(ex, 200, html, "text/html; charset=utf-8");
    }

    private String loadResource(String path) {
        try (InputStream in = getClass().getResourceAsStream(path)) {
            if (in == null) return null;
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            return null;
        }
    }

    // ----- API -----
    private void handleApi(HttpExchange ex, String path, String method) throws IOException {
        String sub = path.substring("/api/".length());

        boolean write = !"GET".equalsIgnoreCase(method);
        if (write && !authOk(ex)) { send(ex, 401, "{\"error\":\"unauthorized\"}", "application/json"); return; }

        JsonObject out = new JsonObject();

        if (sub.startsWith("stats") && method.equals("GET")) {
            Map<String, Long> s = db.stats();
            out.addProperty("flags", s.getOrDefault("flags", 0L));
            out.addProperty("bans", s.getOrDefault("bans", 0L));
            out.addProperty("kicks", s.getOrDefault("kicks", 0L));
            send(ex, 200, gson.toJson(out), "application/json");

        } else if (sub.startsWith("flags")) {
            if (method.equals("GET")) {
                java.util.Map<String, String> q = query(ex);
                int limit = parseInt(q.get("limit"), 100);
                String player = q.get("player");
                String check = q.get("check");
                List<Flag> flags = db.listFlags(limit, player, check);
                send(ex, 200, gson.toJson(flags), "application/json");
            } else {
                send(ex, 405, "{\"error\":\"method not allowed\"}", "application/json");
            }

        } else if (sub.startsWith("bans")) {
            if (method.equals("GET")) {
                java.util.Map<String, String> q = query(ex);
                String status = q.get("status");
                List<Ban> bans = db.listBans(status);
                send(ex, 200, gson.toJson(bans), "application/json");
            } else if (path.contains("/status")) {
                String banId = path.replaceAll(".*/bans/([0-9]+)/status.*", "$1");
                JsonObject body = parseBody(ex);
                String status = body.has("status") ? body.get("status").getAsString() : "active";
                db.updateBanStatus(Long.parseLong(banId), status);
                out.addProperty("ok", true);
                send(ex, 200, gson.toJson(out), "application/json");
            } else {
                send(ex, 405, "{\"error\":\"method not allowed\"}", "application/json");
            }

        } else if (sub.startsWith("kicks") && method.equals("GET")) {
            java.util.Map<String, String> q = query(ex);
            List<Kick> kicks = db.listKicks(parseInt(q.get("limit"), 100));
            send(ex, 200, gson.toJson(kicks), "application/json");

        } else if (sub.startsWith("config")) {
            if (method.equals("GET")) {
                out = configAsJson();
                send(ex, 200, gson.toJson(out), "application/json");
            } else if (method.equals("POST")) {
                JsonObject body = parseBody(ex);
                applyConfig(body);
                send(ex, 200, gson.toJson(configAsJson()), "application/json");
            } else {
                send(ex, 405, "{\"error\":\"method not allowed\"}", "application/json");
            }
        } else {
            send(ex, 404, "{\"error\":\"not found\"}", "application/json");
        }
    }

    private JsonObject configAsJson() {
        JsonObject o = new JsonObject();
        o.addProperty("vlToFlag", cfg.vlToFlag());
        o.addProperty("flyMaxUpVelocity", cfg.flyMaxUpVelocity());
        o.addProperty("speedExcessMargin", cfg.speedExcessMargin());
        o.addProperty("reachMax", cfg.reachMax());
        o.addProperty("noSwingEnabled", cfg.noSwingEnabled());
        o.addProperty("autoBanAfterFlags", cfg.autoBanAfterFlags());
        o.addProperty("autoAction", cfg.autoAction());
        return o;
    }

    private void applyConfig(JsonObject body) {
        // Only the live-tunable keys are accepted via the API.
        setDouble(body, "vlToFlag", "vlToFlag");
        setDouble(body, "flyMaxUpVelocity", "flyMaxUpVelocity");
        setDouble(body, "speedExcessMargin", "speedExcessMargin");
        setDouble(body, "reachMax", "reachMax");
        setBool(body, "noSwingEnabled", "noSwingEnabled");
        setDouble(body, "autoBanAfterFlags", "autoBanAfterFlags");
        if (body.has("autoAction") && !body.get("autoAction").isJsonNull()) {
            db.setSetting("autoAction", body.get("autoAction").getAsString());
        }
    }

    private void setDouble(JsonObject body, String jsonKey, String dbKey) {
        if (body.has(jsonKey) && !body.get(jsonKey).isJsonNull()) {
            db.setSetting(dbKey, String.valueOf(body.get(jsonKey).getAsDouble()));
        }
    }
    private void setBool(JsonObject body, String jsonKey, String dbKey) {
        if (body.has(jsonKey) && !body.get(jsonKey).isJsonNull()) {
            db.setSetting(dbKey, body.get(jsonKey).getAsBoolean() ? "1" : "0");
        }
    }

    private boolean authOk(HttpExchange ex) {
        String token = cfg.webToken();
        if (token.isEmpty()) return true;
        String got = ex.getRequestHeaders().getFirst("X-Api-Token");
        return token.equals(got);
    }

    private java.util.Map<String, String> query(HttpExchange ex) {
        var map = new java.util.LinkedHashMap<String, String>();
        String q = ex.getRequestURI().getRawQuery();
        if (q != null) {
            for (String kv : q.split("&")) {
                String[] p = kv.split("=", 2);
                if (p.length == 2) map.put(p[0], decode(p[1]));
                else if (p.length == 1) map.put(p[0], "");
            }
        }
        return map;
    }

    private String decode(String s) {
        try { return java.net.URLDecoder.decode(s, StandardCharsets.UTF_8); }
        catch (Exception e) { return s; }
    }

    private JsonObject parseBody(HttpExchange ex) throws IOException {
        String raw = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        try { return JsonParser.parseString(raw).getAsJsonObject(); }
        catch (Exception e) { return new JsonObject(); }
    }

    private int parseInt(String s, int def) {
        try { return Integer.parseInt(s == null ? "" : s.trim()); }
        catch (NumberFormatException e) { return def; }
    }

    private void send(HttpExchange ex, int code, String body, String contentType) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        ex.sendResponseHeaders(code, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}