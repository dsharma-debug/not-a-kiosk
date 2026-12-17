import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Alert;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import java.nio.file.Files;
import java.nio.file.Path;

/** Adds Elizabeth's in-window assistant to each kiosk screen. */
public class KioskWithElizabeth extends Application {
    private ElizabethView assistantView;

    @Override public void start(Stage stage) {
        new NotAKioskApp().start(stage);
    }

    public static void attach(Stage stage) {
        KioskWithElizabeth integration = new KioskWithElizabeth();
        stage.sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene != null) integration.addLauncher(stage, newScene);
        });
    }

    private void addLauncher(Stage owner, Scene scene) {
        Parent original = scene.getRoot();
        scene.setRoot(new StackPane()); // Detach the original root before putting it in the overlay.

        Button launch = new Button("Ask Elizabeth");
        launch.setId("elizabeth-launcher");
        launch.setAccessibleText("Open Elizabeth shopping assistant");
        launch.setMinHeight(52);
        launch.setStyle("-fx-background-color: #126957; -fx-text-fill: white;"
                + "-fx-background-radius: 26; -fx-padding: 7 18 7 8; -fx-font-size: 14px;"
                + "-fx-font-weight: bold; -fx-cursor: hand;"
                + "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.32), 12, 0.15, 0, 3);");
        Path imagePath = Path.of("ai-chatbot", "assets", "elizabeth.png");
        if (Files.isRegularFile(imagePath)) {
            ImageView portrait = new ImageView(new Image(imagePath.toUri().toString()));
            portrait.setFitHeight(44);
            portrait.setFitWidth(38);
            portrait.setPreserveRatio(true);
            portrait.setSmooth(true);
            launch.setGraphic(portrait);
        }
        StackPane root = new StackPane(original, launch);
        launch.setOnAction(event -> openAssistant(owner, root));
        StackPane.setAlignment(launch, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(launch, new Insets(0, 22, 22, 0));
        scene.setRoot(root);
    }

    private void openAssistant(Stage owner, StackPane root) {
        if (assistantView == null) {
            ChatbotCart cart = new ChatbotCart();
            ElizabethAssistant assistant = new ElizabethAssistant(SampleCatalog.createDepartments(), cart);
            Runnable review = () -> {
                Alert alert = new Alert(Alert.AlertType.INFORMATION);
                alert.initOwner(owner);
                alert.setTitle("Demo cart review");
                alert.setHeaderText("Assistant prototype — no order is placed");
                alert.setContentText(cart.getReceipt());
                alert.showAndWait();
            };
            assistantView = new ElizabethView(assistant, cart, review, () -> {
                if (assistantView.getParent() instanceof StackPane parent) parent.getChildren().remove(assistantView);
            });
            assistantView.setId("elizabeth-assistant");
        }
        if (assistantView.getParent() instanceof StackPane parent && parent != root) parent.getChildren().remove(assistantView);
        if (!root.getChildren().contains(assistantView)) root.getChildren().add(assistantView);
        assistantView.toFront();
    }

    public static void main(String[] args) { launch(args); }
}
