import java.util.List;

/** Optional integration check requiring a running Ollama with qwen3:4b. */
public class LocalModelSmoke {
    public static void main(String[] args) throws Exception {
        ChatbotCart cart = new ChatbotCart();
        ElizabethAssistant assistant = new ElizabethAssistant(SampleCatalog.createDepartments(), cart);
        ShoppingAI.Result reply = new LocalShoppingAI().ask(
                ShoppingAI.catalogSnapshot(assistant.catalog(), cart), ShoppingAI.cartSnapshot(cart),
                List.of(new ElizabethAssistant.Message(true, "Recommend one inexpensive drink. What should I add?")));
        if (reply.message().isBlank() || reply.productCodes().isEmpty()) throw new AssertionError("No recommendation returned");
        for (String code : reply.productCodes()) {
            if (assistant.catalog().stream().noneMatch(p -> p.getProductCode().equals(code))) throw new AssertionError("Unknown product code");
        }
        if (!cart.isEmpty()) throw new AssertionError("Model changed the cart");
        System.out.println("PASS: local model produced a catalog recommendation without changing cart");
        System.out.println(reply.message());
    }
}
