import javafx.application.Platform;
import javafx.embed.swing.SwingFXUtils;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import javax.imageio.ImageIO;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/** Exercises direct kiosk startup, the embedded assistant and navigation. */
public class KioskLauncherTest {
    private static List<Node> nodes(Node root) {
        List<Node> result = new ArrayList<>(); result.add(root);
        if (root instanceof Parent parent) for (Node child : parent.getChildrenUnmodifiable()) result.addAll(nodes(child));
        return result;
    }
    private static Button find(Stage stage, String text) {
        return nodes(stage.getScene().getRoot()).stream().filter(n -> n instanceof Button b && text.equals(b.getText()))
                .map(n -> (Button) n).findFirst().orElseThrow(() -> new AssertionError("Missing button: " + text));
    }
    public static void main(String[] args) {
        Platform.startup(() -> Platform.runLater(() -> {
            try {
                Stage kiosk = new Stage();
                new NotAKioskApp().start(kiosk);
                kiosk.getScene().getRoot().applyCss(); kiosk.getScene().getRoot().layout();
                Button launch = find(kiosk, "Ask Elizabeth");
                if (StackPane.getAlignment(launch) != Pos.BOTTOM_RIGHT) throw new AssertionError("Button not positioned bottom-right");
                if (launch.getGraphic() == null) throw new AssertionError("Mascot missing");
                if (args.length > 0) ImageIO.write(SwingFXUtils.fromFXImage(kiosk.getScene().snapshot(null), null), "png", new File(args[0]));
                launch.fire();
                if (kiosk.getScene().lookup("#elizabeth-assistant") == null) throw new AssertionError("Assistant did not open in the kiosk");
                if (args.length > 1) ImageIO.write(SwingFXUtils.fromFXImage(kiosk.getScene().snapshot(null), null), "png", new File(args[1]));
                long windows = javafx.stage.Window.getWindows().stream().filter(javafx.stage.Window::isShowing).count();
                if (windows != 1) throw new AssertionError("Assistant opened an additional window");
                launch.fire();
                if (nodes(kiosk.getScene().getRoot()).stream().filter(n -> "elizabeth-assistant".equals(n.getId())).count() != 1) throw new AssertionError("Duplicate assistant view");
                find(kiosk, "Close assistant").fire();
                if (kiosk.getScene().lookup("#elizabeth-assistant") != null) throw new AssertionError("Assistant did not close");
                launch.fire();
                if (kiosk.getScene().lookup("#elizabeth-assistant") == null) throw new AssertionError("Assistant did not reopen");
                find(kiosk, "Close assistant").fire();
                find(kiosk, "GUEST ORDER").fire();
                find(kiosk, "Ask Elizabeth");
                find(kiosk, "BROWSE DEPARTMENTS").fire();
                find(kiosk, "Ask Elizabeth");
                find(kiosk, "BACK").fire();
                find(kiosk, "Ask Elizabeth");
                System.out.println("PASS: direct startup, in-window assistant, open/reopen and kiosk navigation");
                kiosk.close(); Platform.exit();
            } catch (Throwable ex) { ex.printStackTrace(); System.exit(1); }
        }));
    }
}
