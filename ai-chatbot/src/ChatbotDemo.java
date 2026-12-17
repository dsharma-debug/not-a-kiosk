import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Alert;
import javafx.stage.Stage;

/** Standalone AI prototype. The existing kiosk remains unchanged. */
public class ChatbotDemo extends Application {
    @Override public void start(Stage stage) {
        ChatbotCart cart = new ChatbotCart();
        ElizabethAssistant assistant = new ElizabethAssistant(SampleCatalog.createDepartments(), cart);
        Runnable review = () -> {
            Alert alert = new Alert(Alert.AlertType.INFORMATION);
            alert.setTitle("Demo cart review");
            alert.setHeaderText("Assistant prototype — no order is placed");
            alert.setContentText(cart.getReceipt());
            alert.initOwner(stage);
            alert.showAndWait();
        };
        stage.setTitle("Elizabeth — shopping assistant prototype");
        stage.setMinWidth(900); stage.setMinHeight(640);
        stage.setScene(new Scene(new ElizabethView(assistant, cart, review, stage::close), 1220, 760));
        stage.show();
    }
    public static void main(String[] args) { launch(args); }
}
