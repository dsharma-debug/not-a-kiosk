import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A local catalog assistant. No external model, network calls, or payment authority. */
public class ElizabethAssistant {
    public record Message(boolean shopper, String text) {}
    public record Reply(String text, List<Product> products, boolean reviewCheckout) {}
    private static final Pattern BUDGET = Pattern.compile("(?:under|below|up to|budget(?: of)?|less than)\\s*\\$?\\s*(\\d+(?:\\.\\d{1,2})?)(?![\\d.])");
    private static final Pattern ADD = Pattern.compile("^(?:add|buy)\\s+(?:(\\d+)\\s+)?(.+?)(?:\\s+to (?:my |the )?cart)?$");
    private static final Pattern REMOVE = Pattern.compile("^remove\\s+(.+?)(?:\\s+from (?:my |the )?cart)?$");
    private static final Set<String> FILLER = Set.of("i", "me", "my", "a", "an", "the", "some", "please", "find", "show", "want", "need", "looking", "for", "can", "you", "get", "recommend", "suggest", "something", "items", "products", "and", "with", "dollars");
    private final List<Department> departments;
    private final ChatbotCart cart;
    private final ArrayList<Message> history = new ArrayList<>();
    private List<Product> suggestions = List.of();
    private List<String> lastTerms = List.of();
    private Double budget;

    public ElizabethAssistant(List<Department> departments, ChatbotCart cart) {
        this.departments = departments;
        this.cart = cart;
        reset();
    }

    public void reset() {
        history.clear();
        suggestions = List.of();
        lastTerms = List.of();
        budget = null;
        history.add(new Message(false, "Hi! I’m Elizabeth, your shopping assistant. Tell me what you’re looking for, and I’ll help you find it. You can add products and review your cart here."));
    }

    public List<Message> history() { return List.copyOf(history); }
    public void shopperSaid(String text) { history.add(new Message(true, text)); }
    public void removeThinking() {
        if (!history.isEmpty() && history.get(history.size() - 1).text().equals("Thinking…")) history.remove(history.size() - 1);
    }
    public void showSuggestions(List<Product> products) { suggestions = List.copyOf(products); }
    public List<Product> catalog() { return List.copyOf(products()); }
    public List<Product> suggestions() { return List.copyOf(suggestions); }
    public Double budget() { return budget; }
    public void note(String text) {
        history.add(new Message(false, text));
        if (history.size() > 60) history.subList(1, history.size() - 59).clear();
    }
    public static String money(double amount) { return String.format(Locale.US, "$%.2f", amount); }

    public Reply respond(String input) {
        String original = input == null ? "" : input.trim();
        if (original.isEmpty()) return new Reply("", suggestions, false);
        if (original.length() > 500) {
            return finish("Please keep your request under 500 characters.", suggestions, false);
        }
        history.add(new Message(true, original));
        String query = original.toLowerCase(Locale.ROOT).replaceFirst("^please\\s+", "").replaceAll("[.!?]+$", "").trim();
        try {
            if (Set.of("checkout", "check out", "pay", "ready to checkout", "i'm ready to checkout", "review order").contains(query)) {
                cart.validateCheckout();
                return finish("Your total is " + money(cart.getTotal()) + ". Review your order next, then choose Confirm demo order. No real payment is collected.", List.of(), true);
            }
            if (Set.of("cart", "my cart", "show cart", "show my cart", "total", "receipt").contains(query)) {
                return finish(cart.getReceipt(), List.of(), false);
            }
            if (Set.of("hello", "hi", "help", "what can you do").contains(query)) {
                return finish("I can find catalog items, filter by budget, add exact products, and remove them. Try “find school supplies”, “add 2 Cola”, “remove Cola”, or “checkout”. You can also use the cart controls. I use local matching, so short, specific requests work best.", List.of(), false);
            }
            if (query.equals("clear budget")) {
                budget = null;
                return finish("Budget cleared. Your cart is unchanged.", List.of(), false);
            }
            Matcher add = ADD.matcher(query);
            if (add.matches()) {
                int quantity = add.group(1) == null ? 1 : Integer.parseInt(add.group(1));
                Product product = resolve(add.group(2));
                if (product == null) return ambiguous(add.group(2));
                return finish(addProduct(product, quantity), List.of(), false);
            }
            Matcher remove = REMOVE.matcher(query);
            if (remove.matches()) {
                Product product = resolve(remove.group(1));
                if (product == null) {
                    return finish("Please use the full name shown in your cart to remove an item. You can also use its Remove button. Your cart is unchanged.", List.of(), false);
                }
                if (cart.getQuantity(product) == 0) return finish(product.getName() + " isn’t in your cart.", List.of(), false);
                cart.setQuantity(product, 0);
                return finish("Removed " + product.getName() + ". Your total is " + money(cart.getTotal()) + ".", List.of(), false);
            }
            boolean cheaper = Set.of("cheaper", "something cheaper", "cheaper options").contains(query);
            Matcher amount = BUDGET.matcher(query);
            boolean hasBudget = amount.find();
            if (hasBudget) {
                double parsed = Double.parseDouble(amount.group(1));
                if (parsed <= 0 || parsed > 100000) return finish("Choose a budget between $0.01 and $100,000.", List.of(), false);
                budget = parsed;
                query = amount.replaceAll("");
            }
            List<String> terms = cheaper ? lastTerms : terms(query);
            if (terms.isEmpty() && hasBudget) terms = lastTerms;
            if (terms.isEmpty() && !hasBudget && !cheaper) return finish("What are you shopping for? Try drinks, school supplies, or dry hair.", List.of(), false);
            lastTerms = terms;
            ArrayList<Product> matches = new ArrayList<>();
            for (Product p : products()) {
                if (!p.isAvailable() || p.getQuantityInStock() <= cart.getQuantity(p) || !Double.isFinite(p.getPrice()) || p.getPrice() < 0) continue;
                String searchable = normalize(p.getName() + " " + p.getDescription());
                boolean relevant = true;
                for (String term : terms) {
                    if (!matchesTerm(searchable, term)) { relevant = false; break; }
                }
                if (relevant && (budget == null || ChatbotCart.totalForSubtotal(cart.getSubtotal() + p.getPrice()) <= budget)) matches.add(p);
            }
            matches.sort(Comparator.comparingDouble(Product::getPrice));
            List<Product> shown = List.copyOf(matches.subList(0, Math.min(6, matches.size())));
            String text = shown.isEmpty()
                    ? "I couldn’t find an available match" + (budget == null ? "." : " within your budget.") + " Try fewer keywords or a larger budget. Your cart is unchanged."
                    : "Here are " + shown.size() + " in-stock options, lowest price first. Choose Add to put one in your cart.";
            if (budget != null) text += "\nBudget: " + money(budget) + " for the whole cart including demo tax. Each option fits individually; adding several may exceed it.";
            return finish(text, shown, false);
        } catch (NumberFormatException ex) {
            return finish("Please use a smaller whole-number quantity, such as “add 2 Cola”. Your cart is unchanged.", List.of(), false);
        } catch (InvalidQuantityException ex) {
            return finish(ex.getMessage() + " Your cart is unchanged.", List.of(), false);
        }
    }

    public String addProduct(Product product, int quantity) throws InvalidQuantityException {
        product.validateOrderQuantity(quantity);
        if (!Double.isFinite(product.getPrice()) || product.getPrice() < 0) {
            throw new InvalidQuantityException("This product’s price needs a staff check.");
        }
        double nextTotal = ChatbotCart.totalForSubtotal(cart.getSubtotal() + product.getPrice() * quantity);
        if (budget != null && nextTotal > budget) {
            throw new InvalidQuantityException("That would bring your total to " + money(nextTotal) + ", above your " + money(budget) + " budget. Change or clear the budget to continue.");
        }
        cart.addItem(product, quantity);
        return "Added " + quantity + " × " + product.getName() + ". Your total is " + money(cart.getTotal()) + ".";
    }

    private Reply ambiguous(String name) {
        List<Product> matches = products().stream().filter(p -> normalize(p.getName()).contains(normalize(name))).limit(6).toList();
        return finish(matches.isEmpty() ? "I couldn’t identify that product. Use its exact catalog name, or ask me to find it first. Your cart is unchanged."
                : "Which product did you mean? Choose one below, or type its full name. Your cart is unchanged.", matches, false);
    }

    private Product resolve(String name) {
        String target = normalize(name);
        for (Product p : products()) {
            if (normalize(p.getName()).equals(target) || p.getProductCode().equalsIgnoreCase(name.trim())) return p;
        }
        List<Product> matches = products().stream().filter(p -> normalize(p.getName()).contains(target)).toList();
        return matches.size() == 1 ? matches.get(0) : null;
    }

    private List<Product> products() {
        ArrayList<Product> result = new ArrayList<>();
        for (Department department : departments) result.addAll(department.getProducts());
        return result;
    }

    private Reply finish(String text, List<Product> products, boolean checkout) {
        suggestions = List.copyOf(products);
        note(text);
        return new Reply(text, suggestions, checkout);
    }

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    private static List<String> terms(String query) {
        ArrayList<String> result = new ArrayList<>();
        for (String word : normalize(query).split(" +")) {
            if (word.isEmpty() || FILLER.contains(word)) continue;
            String term = switch (word) {
                case "drinks", "beverages", "beverage" -> "drink";
                case "snacks" -> "snack";
                case "supplies" -> "supply";
                case "cheap", "cheapest", "affordable" -> "";
                default -> word;
            };
            if (!term.isEmpty()) result.add(term);
        }
        // "School supplies" includes school catalog items even when tagged only "school".
        if (result.contains("school")) result.remove("supply");
        return result;
    }

    private static boolean matchesTerm(String text, String term) {
        for (String word : text.split(" +")) {
            if (word.equals(term) || (term.length() >= 4 && word.startsWith(term))) return true;
        }
        return false;
    }
}
