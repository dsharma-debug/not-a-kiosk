import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class LocalShoppingAITest {
    public static void main(String[] args) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/chat", exchange -> {
            JsonObject request = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (!"test-model".equals(request.get("model").getAsString()) || request.get("stream").getAsBoolean()
                    || !request.has("format") || exchange.getRequestHeaders().containsKey("Authorization")) throw new AssertionError("Bad local request");
            int n = calls.getAndIncrement();
            String response = n == 0
                    ? "{\"done\":true,\"done_reason\":\"stop\",\"message\":{\"content\":\"{\\\"message\\\":\\\"Try Cola\\\",\\\"product_codes\\\":[\\\"D201\\\"]}\"}}"
                    : n == 1 ? "{\"done\":false}" : "{}";
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(n == 2 ? 404 : 200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/chat");
            LocalShoppingAI ai = new LocalShoppingAI(HttpClient.newHttpClient(), endpoint, "test-model");
            var result = ai.ask("[]", "{}", List.of(new ElizabethAssistant.Message(true, "drink")));
            if (!result.message().equals("Try Cola") || !result.productCodes().equals(List.of("D201"))) throw new AssertionError("Invalid answer");
            try { ai.ask("[]", "{}", List.of()); throw new AssertionError("Incomplete response accepted"); }
            catch (IllegalStateException e) { if (!e.getMessage().contains("incomplete")) throw e; }
            try { ai.ask("[]", "{}", List.of()); throw new AssertionError("Missing model accepted"); }
            catch (IllegalStateException e) { if (!e.getMessage().contains("missing")) throw e; }
            System.out.println("PASS: local request, answer, incomplete response and missing model");
        } finally { server.stop(0); }
    }
}
