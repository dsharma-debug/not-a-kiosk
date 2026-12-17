import javafx.animation.Interpolator;
import javafx.animation.Animation;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.Timeline;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.AccessibleRole;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.Pane;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;
import javafx.scene.shape.Ellipse;
import javafx.scene.shape.Line;
import javafx.scene.shape.QuadCurve;
import javafx.scene.transform.Rotate;
import javafx.stage.Window;
import javafx.util.Duration;
import java.nio.file.Files;
import java.nio.file.Path;

/** Front-facing, whole-character poses for Elizabeth's sign exchange. */
public class ElizabethMascot extends Pane {
    public enum State { IDLE, THINKING, ANSWER, ERROR }
    private static final double BOARD_ANGLE = 14;
    private final Group sign = new Group();
    private final Label signText = new Label();
    private final ImageView character;
    private final ImageView handOverlay;
    private final Image poses;
    private final Timeline swap;
    private final Group eyelids = new Group(closedEye(78.3, 92.5), closedEye(128.8, 92.5));
    private final Timeline blink;
    private State state;
    private String desiredText;
    private Window observedWindow;
    private final javafx.beans.value.ChangeListener<Boolean> showingListener = (observable, before, showing) -> updateMotion();
    private final javafx.beans.value.ChangeListener<Window> windowListener = (observable, before, after) -> observeWindow(after);

    public ElizabethMascot() {
        setId("elizabeth-mascot");
        setMinSize(355, 295); setPrefSize(355, 295); setMaxSize(355, 295);
        setAccessibleRole(AccessibleRole.TEXT);
        setMouseTransparent(true);

        Path sheet = Path.of("ai-chatbot", "assets", "elizabeth-hand-poses-outward.png");
        poses = Files.isRegularFile(sheet) ? new Image(sheet.toUri().toString()) : null;
        character = poseView(poses);
        character.setId("elizabeth-character");
        handOverlay = poseView(poses);
        // Keep the raised hand in front of the sign's handle.
        handOverlay.setClip(new Rectangle(190, 75, 33, 34));
        setPose(0);

        // The board and centered handle share a rotation, keeping them at 90°.
        Rectangle handle = new Rectangle(44, 58, 7, 52);
        handle.setFill(Color.web("#d8d9d7")); handle.setStroke(Color.web("#202020")); handle.setStrokeWidth(1.2);
        Rectangle board = new Rectangle(1.5, 0, 92, 63);
        board.setFill(Color.web("#efedf3")); board.setStroke(Color.web("#161616")); board.setStrokeWidth(1.8);
        signText.setMinSize(74, 47); signText.setPrefSize(74, 47); signText.setMaxSize(74, 47);
        signText.setLayoutX(10.5); signText.setLayoutY(8);
        signText.setAlignment(Pos.CENTER); signText.setWrapText(true);
        signText.setStyle("-fx-font-family: 'Arial'; -fx-font-weight: bold; -fx-font-size: 18px; -fx-text-fill: #263b36;");
        signText.setVisible(false); // The requested pose reference has a blank board.
        sign.getChildren().addAll(handle, board, signText);
        sign.setLayoutX(153); sign.setLayoutY(24);
        sign.getTransforms().add(new Rotate(BOARD_ANGLE, 77.5, 48));
        sign.setId("elizabeth-sign");
        eyelids.setId("elizabeth-eyelids");
        eyelids.setOpacity(0);
        getChildren().addAll(character, eyelids, sign, handOverlay);

        blink = new Timeline(
                new KeyFrame(Duration.ZERO, new KeyValue(eyelids.opacityProperty(), 0, Interpolator.DISCRETE)),
                new KeyFrame(Duration.seconds(2), new KeyValue(eyelids.opacityProperty(), 1, Interpolator.DISCRETE)),
                new KeyFrame(Duration.seconds(2.16), new KeyValue(eyelids.opacityProperty(), 0, Interpolator.DISCRETE)),
                new KeyFrame(Duration.seconds(4), new KeyValue(eyelids.opacityProperty(), 0, Interpolator.DISCRETE)));
        blink.setCycleCount(Animation.INDEFINITE);

        // The references show a back view. These are complete front-facing
        // poses: hand raised, hand moving down, hand behind the lower back.
        // The sign moves down behind the body; its text changes only when hidden.
        swap = new Timeline(
                new KeyFrame(Duration.ZERO, e -> setPose(0),
                        new KeyValue(sign.translateXProperty(), 0), new KeyValue(sign.translateYProperty(), 0),
                        new KeyValue(sign.opacityProperty(), 1)),
                new KeyFrame(Duration.millis(70), e -> { sign.toBack(); setPose(1); }),
                new KeyFrame(Duration.millis(180), e -> setPose(2),
                        new KeyValue(sign.translateXProperty(), -90, Interpolator.EASE_IN),
                        new KeyValue(sign.translateYProperty(), 165, Interpolator.EASE_IN)),
                new KeyFrame(Duration.millis(190), new KeyValue(sign.opacityProperty(), 0, Interpolator.DISCRETE)),
                new KeyFrame(Duration.millis(250), e -> showText(desiredText)),
                new KeyFrame(Duration.millis(300), new KeyValue(sign.opacityProperty(), 1, Interpolator.DISCRETE),
                        new KeyValue(sign.translateXProperty(), -90), new KeyValue(sign.translateYProperty(), 165)),
                new KeyFrame(Duration.millis(350), e -> setPose(1)),
                new KeyFrame(Duration.millis(440), e -> { setPose(0); showSignInHand(); }),
                new KeyFrame(Duration.millis(480),
                        new KeyValue(sign.translateXProperty(), 0, Interpolator.EASE_OUT),
                        new KeyValue(sign.translateYProperty(), 0, Interpolator.EASE_OUT)));
        swap.setOnFinished(e -> {
            if (!signText.getText().equals(desiredText) && isShowing()) startSwap();
        });

        sceneProperty().addListener((observable, before, after) -> {
            if (before != null) before.windowProperty().removeListener(windowListener);
            if (after != null) {
                after.windowProperty().addListener(windowListener);
                observeWindow(after.getWindow());
            } else observeWindow(null);
        });
        setState(State.IDLE);
    }

    private static ImageView poseView(Image image) {
        ImageView view = new ImageView(image);
        view.setPreserveRatio(true); view.setSmooth(true);
        view.setFitWidth(264); view.setFitHeight(264);
        view.setLayoutX(-20); view.setLayoutY(30);
        return view;
    }
    private static Group closedEye(double x, double y) {
        // Cover the open eye and its raised lashes, then redraw the lashes
        // along the closed lid so they move down together during a blink.
        Ellipse cover = new Ellipse(x, y - 4, 18, 22);
        cover.setFill(Color.web("#f1f0f3"));
        QuadCurve lid = new QuadCurve(x - 10, y, x, y + 6, x + 10, y);
        lid.setFill(Color.TRANSPARENT); lid.setStroke(Color.web("#181818")); lid.setStrokeWidth(1.7);
        Line leftLash = lash(x - 6, y + 1.8, x - 9, y - 2.5);
        Line middleLash = lash(x, y + 3, x, y - 2);
        Line rightLash = lash(x + 6, y + 1.8, x + 9, y - 2.5);
        return new Group(cover, lid, leftLash, middleLash, rightLash);
    }
    private static Line lash(double x1, double y1, double x2, double y2) {
        Line line = new Line(x1, y1, x2, y2);
        line.setStroke(Color.web("#181818")); line.setStrokeWidth(1.3);
        return line;
    }
    private void setPose(int frame) {
        if (poses != null) {
            double width = poses.getWidth() / 3;
            character.setViewport(new Rectangle2D(frame * width, 0, width, poses.getHeight()));
            handOverlay.setViewport(new Rectangle2D(0, 0, width, poses.getHeight()));
        }
        handOverlay.setVisible(frame == 0);
    }
    public State getState() { return state; }
    public String getSignText() { return signText.getText(); }
    public void setState(State next) {
        state = next;
        desiredText = switch (next) {
            case IDLE -> "Hi there!";
            case THINKING -> "Let me\ncheck…";
            case ANSWER -> "Here you go!";
            case ERROR -> "Let's try\nthat again";
        };
        if (!isShowing()) { resetSign(); showText(desiredText); }
        else if (swap.getStatus() != Animation.Status.RUNNING && !desiredText.equals(signText.getText())) startSwap();
    }
    private void showText(String text) {
        signText.setText(text);
        setAccessibleText("Elizabeth's sign: " + text.replace('\n', ' '));
    }
    private void showSignInHand() { sign.toFront(); handOverlay.toFront(); }
    private void startSwap() { swap.playFromStart(); }
    private void resetSign() {
        swap.stop(); sign.setTranslateX(0); sign.setTranslateY(0); sign.setOpacity(1);
        setPose(0); showSignInHand();
    }
    private boolean isShowing() { return observedWindow != null && observedWindow.isShowing(); }
    private void observeWindow(Window window) {
        if (observedWindow != null) observedWindow.showingProperty().removeListener(showingListener);
        observedWindow = window;
        if (window != null) window.showingProperty().addListener(showingListener);
        updateMotion();
    }
    private void updateMotion() {
        if (isShowing()) {
            blink.playFromStart();
        } else {
            blink.stop();
            eyelids.setOpacity(0);
            resetSign();
            if (desiredText != null) showText(desiredText);
        }
    }
}
