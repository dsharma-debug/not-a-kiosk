import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SplitPane;
import javafx.scene.control.TextField;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.nio.file.Files;
import java.nio.file.Path;

/** Elizabeth's standalone conversation and demo cart. */
public class ElizabethView extends BorderPane {
    private final ElizabethAssistant assistant;
    private final AgentCart cart;
    private final Runnable checkout;
    private final ShoppingAI ai = new LocalShoppingAI();
    private final VBox messages = new VBox(12);
    private final VBox basket = new VBox(12);
    private final ScrollPane conversation = scroll(messages);
    private final TextField input = new TextField();
    private static final String INK = "#182b36";
    private static final String MUTED = "#526671";
    private static final String ACCENT = "#126957";

    public ElizabethView(ElizabethAssistant assistant, AgentCart cart, Runnable checkout, Runnable back) {
        this.assistant = assistant;
        this.cart = cart;
        this.checkout = checkout;
        setStyle("-fx-background-color: #f3f5f2; -fx-font-family: 'Arial'; -fx-font-size: 14px;");
        setPadding(new Insets(24));

        Path portraitPath = Path.of("ai-agent", "assets", "elizabeth.png");
        ImageView avatar = new ImageView();
        if (Files.isRegularFile(portraitPath)) avatar.setImage(new Image(portraitPath.toUri().toString()));
        avatar.setFitHeight(112);
        avatar.setFitWidth(100);
        avatar.setPreserveRatio(true);
        avatar.setSmooth(true);
        avatar.setAccessibleText("Elizabeth, the shopping assistant mascot");
        VBox identity = new VBox(3, label("Elizabeth", 25, INK), label("Your personal shopping companion", 14, MUTED));
        Button leave = button("Close assistant", false);
        leave.setOnAction(e -> back.run());
        HBox header = new HBox(14, avatar, identity, spacer(), leave);
        header.setAlignment(Pos.CENTER_LEFT);
        header.setPadding(new Insets(0, 0, 20, 0));
        setTop(header);

        VBox chat = new VBox(12);
        chat.setMinWidth(380);
        chat.setPadding(new Insets(0, 18, 0, 0));
        Label intro = label("A little help, from discovery to checkout.", 18, INK);
        intro.setStyle(intro.getStyle() + "-fx-font-weight: bold;");
        Label local = label("Local AI • Runs on this computer", 12, MUTED);
        HBox prompts = new HBox(8);
        for (String prompt : new String[]{"Drinks under $10", "School supplies", "My cart"}) {
            Button chip = button(prompt, false);
            chip.setStyle(chip.getStyle() + "-fx-font-size: 12px;");
            chip.setOnAction(e -> send(prompt));
            prompts.getChildren().add(chip);
        }
        messages.setPadding(new Insets(8, 12, 12, 0));
        VBox.setVgrow(conversation, Priority.ALWAYS);
        input.setPromptText("Try “add 2 Cola” or “checkout”…");
        input.setAccessibleText("Message Elizabeth");
        input.setMinHeight(48);
        input.setStyle("-fx-background-color: white; -fx-border-color: #8b9c98; -fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 12;");
        input.setOnAction(e -> send(input.getText()));
        Button send = button("Send", true);
        send.setOnAction(e -> send(input.getText()));
        HBox compose = new HBox(8, input, send);
        HBox.setHgrow(input, Priority.ALWAYS);
        chat.getChildren().addAll(intro, local, prompts, conversation, compose,
                label("You choose what goes in your cart. Please don't enter payment details.", 12, MUTED));

        basket.setPadding(new Insets(20));
        basket.setStyle("-fx-background-color: white; -fx-background-radius: 16;");
        ScrollPane cartScroll = scroll(basket);
        cartScroll.setMinWidth(290);
        SplitPane columns = new SplitPane(chat, cartScroll);
        columns.setDividerPositions(0.64);
        columns.setStyle("-fx-background-color: transparent; -fx-padding: 0;");
        setCenter(columns);
        refresh();
        Platform.runLater(input::requestFocus);
    }

    private void send(String text) {
        if (text == null || text.isBlank()) return;
        String message = text.trim();
        if (message.length() > 500) { assistant.note("Please keep your message under 500 characters."); refresh(); return; }
        assistant.shopperSaid(message);
        assistant.showSuggestions(List.of());
        input.clear();
        refresh();
        String catalog = ShoppingAI.catalogSnapshot(assistant.catalog(), cart);
        String basketSnapshot = ShoppingAI.cartSnapshot(cart);
        List<ElizabethAssistant.Message> history = assistant.history();
        setDisable(true);
        assistant.note("Thinking…");
        refresh();
        CompletableFuture.supplyAsync(() -> {
            try { return ai.ask(catalog, basketSnapshot, history); }
            catch (Exception ex) { throw new java.util.concurrent.CompletionException(ex); }
        }).whenComplete((reply, failure) -> Platform.runLater(() -> {
            assistant.removeThinking();
            if (failure != null) {
                Throwable cause = failure.getCause();
                if (cause instanceof IllegalStateException) assistant.note(cause.getMessage());
                else assistant.note("Couldn't reach the local assistant. Check that Ollama is running, then try again.");
            } else {
                ArrayList<Product> options = new ArrayList<>();
                for (String code : reply.productCodes()) {
                    for (Product p : assistant.catalog()) {
                        if (p.getProductCode().equals(code) && p.isAvailable()
                                && p.getQuantityInStock() > cart.getQuantity(p) && !options.contains(p)) options.add(p);
                    }
                }
                assistant.showSuggestions(options);
                assistant.note(reply.message());
            }
            setDisable(false);
            refresh();
            input.requestFocus();
        }));
    }

    private void refresh() {
        messages.getChildren().clear();
        for (ElizabethAssistant.Message message : assistant.history()) {
            Label who = label(message.shopper() ? "YOU" : "ELIZABETH", 11, message.shopper() ? "#e4fff3" : ACCENT);
            who.setStyle(who.getStyle() + "-fx-font-weight: bold;");
            VBox bubble = new VBox(6, who, label(message.text(), 14, message.shopper() ? "white" : INK));
            bubble.setPadding(new Insets(14));
            bubble.setMaxWidth(Double.MAX_VALUE);
            bubble.setStyle("-fx-background-color: " + (message.shopper() ? ACCENT : "white") + "; -fx-background-radius: 12;");
            messages.getChildren().add(bubble);
        }
        for (Product product : assistant.suggestions()) {
            Label name = label(product.getName() + " · " + ElizabethAssistant.money(product.getPrice()), 15, INK);
            name.setStyle(name.getStyle() + "-fx-font-weight: bold;");
            Button add = button("Add one", true);
            add.setAccessibleText("Add one " + product.getName());
            add.setDisable(!product.isAvailable() || cart.getQuantity(product) >= product.getQuantityInStock());
            add.setOnAction(e -> change(product, 1));
            VBox card = new VBox(8, name, label(product.getDescription(), 12, MUTED), add);
            card.setPadding(new Insets(14));
            card.setStyle("-fx-background-color: #e5efe9; -fx-background-radius: 12;");
            messages.getChildren().add(card);
        }
        refreshCart();
        Platform.runLater(() -> conversation.setVvalue(1));
    }

    private void refreshCart() {
        basket.getChildren().clear();
        basket.getChildren().addAll(label("Your cart", 23, INK), label("Review and adjust as you shop", 12, MUTED), new Separator());
        if (cart.isEmpty()) {
            basket.getChildren().add(label("Your next find starts here.\nAsk Elizabeth for ideas.", 15, MUTED));
        }
        for (CartItem item : cart.getItems()) {
            Product p = item.getProduct();
            Button less = button("−", false);
            less.setAccessibleText("Decrease quantity of " + p.getName());
            less.setOnAction(e -> change(p, -1));
            Button more = button("+", false);
            more.setAccessibleText("Increase quantity of " + p.getName());
            more.setDisable(!p.isAvailable() || item.getQuantity() >= p.getQuantityInStock());
            more.setOnAction(e -> change(p, 1));
            Button remove = button("Remove", false);
            remove.setAccessibleText("Remove " + p.getName());
            remove.setOnAction(e -> {
                try {
                    cart.setQuantity(p, 0);
                    assistant.note("Removed " + p.getName() + ".");
                } catch (InvalidQuantityException ex) { assistant.note(ex.getMessage()); }
                refresh();
            });
            HBox controls = new HBox(8, less, label(Integer.toString(item.getQuantity()), 16, INK), more, remove);
            controls.setAlignment(Pos.CENTER_LEFT);
            basket.getChildren().addAll(label(p.getName(), 16, INK),
                    label(ElizabethAssistant.money(p.getPrice()) + " each · " + ElizabethAssistant.money(item.getTotalPrice()), 13, MUTED), controls, new Separator());
        }
        basket.getChildren().addAll(totalRow("Subtotal", cart.getSubtotal()), totalRow("Demo tax · 8.875%", cart.getTax()), totalRow("Total", cart.getTotal()));
        Button review = button("Review checkout →", true);
        review.setMaxWidth(Double.MAX_VALUE);
        review.setDisable(cart.isEmpty());
        review.setOnAction(e -> checkout.run());
        basket.getChildren().addAll(review, label("Prototype cart only. No order or payment is processed.", 12, MUTED));
    }

    private void change(Product product, int delta) {
        try {
            if (delta > 0) assistant.note(assistant.addProduct(product, delta));
            else {
                cart.setQuantity(product, Math.max(0, cart.getQuantity(product) + delta));
                assistant.note("Updated " + product.getName() + ". Your total is " + ElizabethAssistant.money(cart.getTotal()) + ".");
            }
        } catch (InvalidQuantityException ex) { assistant.note(ex.getMessage()); }
        refresh();
    }

    private static HBox totalRow(String name, double amount) {
        return new HBox(8, label(name, 15, INK), spacer(), label(ElizabethAssistant.money(amount), 15, INK));
    }
    private static HBox spacer() {
        HBox space = new HBox();
        HBox.setHgrow(space, Priority.ALWAYS);
        return space;
    }
    private static Label label(String text, int size, String color) {
        Label label = new Label(text);
        label.setWrapText(true);
        label.setMinHeight(Label.USE_PREF_SIZE);
        label.setStyle("-fx-font-size: " + size + "px; -fx-text-fill: " + color + ";");
        return label;
    }
    private static Button button(String text, boolean primary) {
        Button button = new Button(text);
        button.setMinHeight(42);
        button.setStyle("-fx-background-color: " + (primary ? ACCENT : "#e7ece8") + "; -fx-text-fill: " + (primary ? "white" : INK)
                + "; -fx-background-radius: 9; -fx-padding: 10 14; -fx-font-weight: bold; -fx-cursor: hand;");
        return button;
    }
    private static ScrollPane scroll(VBox content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setStyle("-fx-background: #f3f5f2; -fx-background-color: transparent; -fx-padding: 0;");
        return scroll;
    }
}
