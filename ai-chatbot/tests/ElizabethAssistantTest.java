import java.util.ArrayList;

/** Run with assertions enabled; exercises real catalog and cart behavior. */
public class ElizabethAssistantTest {
    private static int checks;
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
    public static void main(String[] args) throws Exception {
        ArrayList<Department> catalog = SampleCatalog.createDepartments();
        ChatbotCart cart = new ChatbotCart();
        ElizabethAssistant muse = new ElizabethAssistant(catalog, cart);
        Product cola = catalog.get(1).getProducts().get(0);
        Product apples = catalog.get(0).getProducts().get(4);
        check(!muse.respond("checkout").reviewCheckout(), "Empty cart must not proceed");
        var drinks = muse.respond("find drinks under $5");
        check(!drinks.products().isEmpty(), "Find affordable drinks");
        for (Product product : drinks.products()) {
            check(product.getDescription().contains("drink"), "No unrelated products");
            check(ChatbotCart.totalForSubtotal(product.getPrice()) <= 5, "Budget includes tax");
        }
        muse.respond("add 1 Cola");
        check(cart.getQuantity(cola) == 1 && ElizabethAssistant.money(cart.getTotal()).equals("$2.71"), "Add and display demo tax");
        muse.respond("add 1 Cola");
        check(cart.getQuantity(cola) == 1, "Reject addition above budget");
        muse.respond("clear budget");
        muse.respond("please add 2 Cola to my cart");
        check(cart.getQuantity(cola) == 3, "Explicit quantity and polite command");
        int before = cart.getQuantity(cola);
        muse.respond("add 0 Cola");
        muse.respond("add -2 Cola");
        muse.respond("add 999999999999 Cola");
        muse.respond("add banana");
        check(cart.getQuantity(cola) == before && cart.getItems().size() == 1, "Invalid requests cannot mutate cart");
        muse.respond("add 2 water");
        check(cart.getItems().size() == 2, "Unique partial name resolves");
        muse.respond("remove water from my cart");
        check(cart.getItems().size() == 1, "Remove command");
        var ambiguous = muse.respond("add 2 c");
        check(ambiguous.text().contains("Which product") && cart.getItems().size() == 1, "Ambiguity never picks a product");
        var ambiguousRemoval = muse.respond("remove c");
        check(ambiguousRemoval.products().isEmpty() && cart.getQuantity(cola) == before, "Ambiguous removal never offers Add buttons");
        muse.respond("add 2147483647 Cola");
        check(cart.getQuantity(cola) == before, "Huge quantity cannot overflow");
        check(muse.respond("checkout").reviewCheckout(), "Valid cart opens review");
        check(cola.getQuantityInStock() == 50, "Review never finalizes order or reduces stock");
        cart.getItems().get(0).setQuantity(999);
        check(cart.getQuantity(cola) == before, "Cart snapshot cannot mutate quantities");
        cart.addItem(apples, 1);
        apples.setQuantityInStock(0);
        try { cart.validateCheckout(); throw new AssertionError("Expected stock rejection"); }
        catch (InvalidQuantityException expected) { checks++; }
        check(cola.getQuantityInStock() == 50 && cart.getQuantity(cola) == before, "Failed checkout is atomic");
        cart.setQuantity(apples, 0);
        cart.validateCheckout();
        check(cola.getQuantityInStock() == 50, "Review does not consume stock");
        cart.setQuantity(cola, 0);
        try { cart.validateCheckout(); throw new AssertionError("Expected empty checkout rejection"); }
        catch (InvalidQuantityException expected) { checks++; }
        muse.reset();
        check(muse.budget() == null && muse.history().size() == 1 && muse.suggestions().isEmpty(), "New session clears context");
        check(muse.respond("find vegan snacks").products().stream().allMatch(p -> p.getName().equals("Vegan Protein Bars")), "Vegan snack search excludes jacket");
        check(!muse.suggestions().isEmpty(), "Vegan snacks has a result");
        muse.respond("find school supplies");
        check(muse.suggestions().stream().anyMatch(p -> p.getName().equals("Notebook")), "School intent finds notebook");
        Product first = muse.suggestions().get(0);
        first.setAvailable(false);
        try { muse.addProduct(first, 1); throw new AssertionError("Expected stale suggestion rejection"); }
        catch (InvalidQuantityException expected) { checks++; }
        check(cart.isEmpty(), "Stale unavailable suggestion cannot be added");
        first.setAvailable(true);
        first.setPrice(Double.NaN);
        try { muse.addProduct(first, 1); throw new AssertionError("Expected invalid price rejection"); }
        catch (InvalidQuantityException expected) { checks++; }
        for (int i = 0; i < 100; i++) muse.note("Cart updated.");
        check(muse.history().size() <= 60, "Transcript remains bounded after cart clicks");
        System.out.println("PASS: " + checks + " Elizabeth/cart checks");
    }
}
