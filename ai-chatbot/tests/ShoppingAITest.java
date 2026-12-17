import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class ShoppingAITest {
    public static void main(String[] args) throws Exception {
        AtomicInteger calls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/responses", exchange -> {
            JsonObject request = JsonParser.parseString(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            if (!request.get("model").getAsString().equals("test-model") || request.get("store").getAsBoolean()
                    || !request.getAsJsonObject("text").getAsJsonObject("format").get("strict").getAsBoolean()
                    || !"Bearer test-key".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                throw new AssertionError("Incorrect request");
            }
            int n = calls.getAndIncrement();
            String response = n == 0
                ? "{\"status\":\"completed\",\"output\":[{\"type\":\"message\",\"content\":[{\"type\":\"output_text\",\"text\":\"{\\\"message\\\":\\\"Try Cola\\\",\\\"product_codes\\\":[\\\"D201\\\"]}\"}]}]}"
                : n == 1 ? "{\"status\":\"incomplete\",\"output\":[]}" : "{}";
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(n == 2 ? 429 : 200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            URI endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/responses");
            ShoppingAI ai = new ShoppingAI(HttpClient.newHttpClient(), endpoint, "test-key", "test-model");
            var result = ai.ask("[]", "{}", List.of(new ElizabethAssistant.Message(true, "I need a drink")));
            if (!result.message().equals("Try Cola") || !result.productCodes().equals(List.of("D201"))) throw new AssertionError("Response parsing failed");
            try { ai.ask("[]", "{}", List.of()); throw new AssertionError("Incomplete response accepted"); }
            catch (IllegalStateException expected) { if (!expected.getMessage().contains("incomplete")) throw expected; }
            try { ai.ask("[]", "{}", List.of()); throw new AssertionError("Rate limit accepted"); }
            catch (IllegalStateException expected) { if (!expected.getMessage().contains("quota")) throw expected; }
            try { new ShoppingAI(HttpClient.newHttpClient(), endpoint, "", "test-model").ask("[]", "{}", List.of()); throw new AssertionError("Missing key accepted"); }
            catch (IllegalStateException expected) { if (!expected.getMessage().contains("OPENAI_API_KEY")) throw expected; }
            System.out.println("PASS: OpenAI request, response, incomplete, rate limit and missing key");
        } finally { server.stop(0); }
    }
}
