import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import java.nio.file.Files;
import java.nio.file.Path;

/** Adds Elizabeth to kiosk screens without changing the original kiosk source. */
public class KioskWithElizabeth extends Application {
    private Stage assistantStage;

    @Override public void start(Stage stage) {
        stage.sceneProperty().addListener((observable, oldScene, newScene) -> {
            if (newScene != null) addLauncher(stage, newScene);
        });
        new NotAKioskApp().start(stage);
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
        Path imagePath = Path.of("ai-agent", "assets", "elizabeth.png");
        if (Files.isRegularFile(imagePath)) {
            ImageView portrait = new ImageView(new Image(imagePath.toUri().toString()));
            portrait.setFitHeight(44);
            portrait.setFitWidth(38);
            portrait.setPreserveRatio(true);
            portrait.setSmooth(true);
            launch.setGraphic(portrait);
        }
        launch.setOnAction(event -> openAssistant(owner));

        StackPane root = new StackPane(original, launch);
        StackPane.setAlignment(launch, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(launch, new Insets(0, 22, 22, 0));
        scene.setRoot(root);
    }

    private void openAssistant(Stage owner) {
        if (assistantStage == null) {
            assistantStage = new Stage();
            assistantStage.initOwner(owner);
            new AgentDemo().start(assistantStage);
        } else {
            assistantStage.show();
        }
        assistantStage.toFront();
        assistantStage.requestFocus();
    }

    public static void main(String[] args) { launch(args); }
}
