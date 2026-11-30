import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.Executors;

public class Main {
    private static final int MAX_URL_LENGTH = 2048;

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        String baseUrl = System.getenv().getOrDefault("PUBLIC_BASE_URL", "http://localhost:" + port);
        Path dataFile = Path.of(System.getenv().getOrDefault(
                "SHORTENER_DATA_FILE", "backend/data/urls.properties"));

        UrlStore store = new UrlStore(dataFile);
        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", exchange -> handle(exchange, store, baseUrl));
        server.setExecutor(Executors.newFixedThreadPool(8));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(0)));
        server.start();
        System.out.println("URL shortener listening on http://localhost:" + port);
        System.out.println("Saving links to " + dataFile.toAbsolutePath());
    }

    private static void handle(HttpExchange exchange, UrlStore store, String baseUrl) throws IOException {
        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");

        String method = exchange.getRequestMethod();
        String path = exchange.getRequestURI().getPath();
        if ("OPTIONS".equals(method)) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        if ("POST".equals(method) && "/api/shorten".equals(path)) {
            shorten(exchange, store, baseUrl);
            return;
        }
        if ("GET".equals(method) && "/api/links".equals(path)) {
            sendJson(exchange, 200, store.allAsJson(baseUrl));
            return;
        }
        if ("GET".equals(method) && path.matches("/[A-Za-z0-9_-]{7}")) {
            String code = path.substring(1);
            String destination = store.find(code);
            if (destination == null) {
                sendText(exchange, 404, "This short link was not found.");
            } else {
                exchange.getResponseHeaders().set("Location", destination);
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            }
            return;
        }
        sendText(exchange, 404, "Not found.");
    }

    private static void shorten(HttpExchange exchange, UrlStore store, String baseUrl) throws IOException {
        byte[] body = exchange.getRequestBody().readNBytes(MAX_URL_LENGTH + 1);
        if (body.length > MAX_URL_LENGTH) {
            sendJson(exchange, 413, "{\"error\":\"URL must be 2048 characters or fewer.\"}");
            return;
        }

        String originalUrl = new String(body, StandardCharsets.UTF_8).trim();
        try {
            URI uri = URI.create(originalUrl);
            if (originalUrl.isEmpty()
                    || !("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                    || uri.getHost() == null) {
                sendJson(exchange, 400, "{\"error\":\"Enter a valid http or https URL.\"}");
                return;
            }

            String code = store.save(originalUrl);
            String shortUrl = baseUrl.replaceAll("/+$", "") + "/" + code;
            sendJson(exchange, 201, "{\"code\":\"" + jsonEscape(code)
                    + "\",\"originalUrl\":\"" + jsonEscape(originalUrl)
                    + "\",\"shortUrl\":\"" + jsonEscape(shortUrl) + "\"}");
        } catch (IllegalArgumentException exception) {
            sendJson(exchange, 400, "{\"error\":\"Enter a valid http or https URL.\"}");
        } catch (IOException exception) {
            exception.printStackTrace(System.err);
            sendJson(exchange, 500, "{\"error\":\"Unable to save this link. Please try again.\"}");
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        send(exchange, status, "application/json; charset=utf-8", body);
    }

    private static void sendText(HttpExchange exchange, int status, String body) throws IOException {
        send(exchange, status, "text/plain; charset=utf-8", body);
    }

    private static void send(HttpExchange exchange, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static String jsonEscape(String value) {
        StringBuilder escaped = new StringBuilder();
        for (char character : value.toCharArray()) {
            switch (character) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (character < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) character));
                    } else {
                        escaped.append(character);
                    }
                }
            }
        }
        return escaped.toString();
    }

    private static final class UrlStore {
        private final Path file;
        private final Map<String, String> links = new LinkedHashMap<>();

        private UrlStore(Path file) throws IOException {
            this.file = file;
            load();
        }

        private synchronized String save(String url) throws IOException {
            String code;
            do {
                code = UUID.randomUUID().toString().replace("-", "").substring(0, 7);
            } while (links.containsKey(code));

            links.put(code, url);
            try {
                persist();
            } catch (IOException exception) {
                links.remove(code);
                throw exception;
            }
            return code;
        }

        private synchronized String find(String code) {
            return links.get(code);
        }

        private synchronized String allAsJson(String baseUrl) {
            List<Map.Entry<String, String>> entries = new ArrayList<>(links.entrySet());
            Collections.reverse(entries);
            StringBuilder json = new StringBuilder("[");
            for (int index = 0; index < entries.size(); index++) {
                Map.Entry<String, String> entry = entries.get(index);
                if (index > 0) {
                    json.append(',');
                }
                json.append("{\"code\":\"").append(jsonEscape(entry.getKey()))
                        .append("\",\"originalUrl\":\"").append(jsonEscape(entry.getValue()))
                        .append("\",\"shortUrl\":\"")
                        .append(jsonEscape(baseUrl.replaceAll("/+$", "") + "/" + entry.getKey()))
                        .append("\"}");
            }
            return json.append(']').toString();
        }

        private void load() throws IOException {
            if (!Files.exists(file)) {
                return;
            }
            Properties properties = new Properties();
            try (var input = Files.newInputStream(file)) {
                properties.load(input);
            }
            for (String code : properties.stringPropertyNames()) {
                links.put(code, properties.getProperty(code));
            }
        }

        private void persist() throws IOException {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Properties properties = new Properties();
            links.forEach(properties::setProperty);
            Path temporaryFile = Files.createTempFile(file.toAbsolutePath().getParent(), "urls-", ".tmp");
            try {
                try (var output = Files.newOutputStream(temporaryFile)) {
                    properties.store(output, "Persisted URL shortener links");
                }
                try {
                    Files.move(temporaryFile, file, StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException exception) {
                    Files.move(temporaryFile, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } finally {
                Files.deleteIfExists(temporaryFile);
            }
        }
    }
}
