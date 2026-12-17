import java.util.ArrayList;

/** Separate demo cart for the assistant prototype; it does not alter the kiosk cart. */
public class ChatbotCart {
    private final ArrayList<CartItem> items = new ArrayList<>();

    public void addItem(Product product, int quantity) throws InvalidQuantityException {
        if (quantity <= 0 || quantity > product.getQuantityInStock() - getQuantity(product))
            throw new InvalidQuantityException("Quantity exceeds available stock.");
        setQuantity(product, getQuantity(product) + quantity);
    }

    public void setQuantity(Product product, int quantity) throws InvalidQuantityException {
        if (quantity < 0) throw new InvalidQuantityException("Quantity cannot be negative.");
        if (quantity > 0) product.validateOrderQuantity(quantity);
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getProduct().getProductCode().equals(product.getProductCode())) {
                if (quantity == 0) items.remove(i); else items.get(i).setQuantity(quantity);
                return;
            }
        }
        if (quantity > 0) items.add(new CartItem(product, quantity));
    }

    public int getQuantity(Product p) {
        for (CartItem item : items) if (item.getProduct().getProductCode().equals(p.getProductCode())) return item.getQuantity();
        return 0;
    }
    public ArrayList<CartItem> getItems() {
        ArrayList<CartItem> copy = new ArrayList<>();
        for (CartItem item : items) copy.add(new CartItem(item.getProduct(), item.getQuantity()));
        return copy;
    }
    public boolean isEmpty() { return items.isEmpty(); }
    public double getSubtotal() { double n = 0; for (CartItem item : items) n += item.getTotalPrice(); return n; }
    public double getTax() { return getSubtotal() * 0.08875; }
    public double getTotal() { return getSubtotal() + getTax(); }
    public static double totalForSubtotal(double subtotal) { return subtotal * 1.08875; }
    public void validateCheckout() throws InvalidQuantityException {
        if (items.isEmpty()) throw new InvalidQuantityException("Your cart is empty.");
        for (CartItem item : items) item.getProduct().validateOrderQuantity(item.getQuantity());
    }
    public String getReceipt() {
        if (items.isEmpty()) return "Cart is empty.";
        StringBuilder text = new StringBuilder();
        for (CartItem item : items) text.append(item.getProduct().getName()).append(" × ").append(item.getQuantity()).append("\n");
        return text.append("\nTotal: ").append(ElizabethAssistant.money(getTotal())).toString();
    }
}
