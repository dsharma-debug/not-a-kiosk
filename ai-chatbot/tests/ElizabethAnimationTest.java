import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.image.ImageView;
import javafx.stage.Stage;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

/** Exercise real asynchronous request states and closing/reopening the assistant window. */
public class ElizabethAnimationTest {
    private static final class FakeAI extends ShoppingAI {
        final CountDownLatch firstStarted = new CountDownLatch(1);
        final CountDownLatch finishFirst = new CountDownLatch(1);
        final CountDownLatch thirdStarted = new CountDownLatch(1);
        final CountDownLatch finishThird = new CountDownLatch(1);
        final AtomicInteger count = new AtomicInteger();
        @Override public Result ask(String catalog, String cart, List<ElizabethAssistant.Message> history) throws Exception {
            int n = count.incrementAndGet();
            if (n == 1) { firstStarted.countDown(); if (!finishFirst.await(10, TimeUnit.SECONDS)) throw new AssertionError("Timed out"); }
            if (n == 2) throw new IllegalStateException("Test service is offline.");
            if (n == 3) { thirdStarted.countDown(); if (!finishThird.await(10, TimeUnit.SECONDS)) throw new AssertionError("Timed out"); }
            return new Result("Cola is available.", List.of("D201"));
        }
    }
    private static <T> T fx(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work); Platform.runLater(task); return task.get(10, TimeUnit.SECONDS);
    }
    private static void check(boolean condition, String text) { if (!condition) throw new AssertionError(text); }
    private static void until(Callable<Boolean> predicate, String message) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) { if (fx(predicate)) return; Thread.sleep(25); }
        throw new AssertionError(message);
    }
    private static List<Node> nodes(Node root) {
        List<Node> result = new ArrayList<>(); result.add(root);
        if (root instanceof Parent p) for (Node child : p.getChildrenUnmodifiable()) result.addAll(nodes(child));
        return result;
    }
    public static void main(String[] args) throws Exception {
        CountDownLatch ready = new CountDownLatch(1);
        Platform.startup(() -> { Platform.setImplicitExit(false); ready.countDown(); });
        check(ready.await(10, TimeUnit.SECONDS), "JavaFX not ready");
        FakeAI ai = new FakeAI();
        Stage stage = fx(() -> {
            ChatbotCart cart = new ChatbotCart();
            ElizabethView view = new ElizabethView(new ElizabethAssistant(SampleCatalog.createDepartments(), cart), cart, () -> {}, () -> {}, ai);
            Stage s = new Stage(); s.setScene(new Scene(view, 1220, 760)); s.show(); return s;
        });
        try {
            ElizabethMascot mascot = fx(() -> (ElizabethMascot) stage.getScene().lookup("#elizabeth-mascot"));
            check(mascot != null && fx(() -> mascot.getState() == ElizabethMascot.State.IDLE && mascot.getSignText().equals("Hi there!")), "Idle sign missing");
            until(() -> stage.getScene().lookup("#elizabeth-eyelids").getOpacity() == 1, "Elizabeth did not blink");
            until(() -> stage.getScene().lookup("#elizabeth-eyelids").getOpacity() == 0, "Elizabeth's eyes did not reopen");
            AtomicBoolean changedInView = new AtomicBoolean();
            fx(() -> {
                Node sign = stage.getScene().lookup("#elizabeth-sign");
                Label text = nodes(sign).stream().filter(n -> n instanceof Label).map(n -> (Label) n).findFirst().orElseThrow();
                text.textProperty().addListener((obs, oldText, newText) -> {
                    if (stage.isShowing() && sign.getOpacity() > 0) changedInView.set(true);
                });
                return null;
            });
            fx(() -> {
                TextField input = nodes(stage.getScene().getRoot()).stream().filter(n -> n instanceof TextField).map(n -> (TextField)n).findFirst().orElseThrow();
                Button send = nodes(stage.getScene().getRoot()).stream().filter(n -> n instanceof Button b && "Send".equals(b.getText())).map(n -> (Button)n).findFirst().orElseThrow();
                input.setText("A drink"); send.fire();
                check(mascot.getState() == ElizabethMascot.State.THINKING && mascot.getSignText().equals("Hi there!"), "Old sign changed before being put away");
                check(!mascot.isDisabled() && send.isDisabled(), "Mascot is disabled or input still active");
                return null;
            });
            check(ai.firstStarted.await(10, TimeUnit.SECONDS), "Fake request did not start");
            until(() -> stage.getScene().lookup("#elizabeth-sign").getTranslateY() > 5
                    && ((ImageView) stage.getScene().lookup("#elizabeth-character")).getViewport().getMinX() > 0,
                    "Elizabeth did not lower the sign and switch to a reaching pose");
            check(fx(() -> stage.getScene().lookup("#elizabeth-sign").getScaleY() == 1), "Sign should retain its height as it turns");
            until(() -> mascot.getSignText().contains("check"), "Thinking sign missing");
            ai.finishFirst.countDown();
            until(() -> mascot.getState() == ElizabethMascot.State.ANSWER, "Success sign missing");
            until(() -> mascot.getSignText().equals("Here you go!"), "Answer sign did not appear");
            fx(() -> {
                check(nodes(stage.getScene().getRoot()).stream().anyMatch(n -> n instanceof Button b && "Add one".equals(b.getText())), "Recommendation missing");
                TextField input = nodes(stage.getScene().getRoot()).stream().filter(n -> n instanceof TextField).map(n -> (TextField)n).findFirst().orElseThrow();
                input.setText("Try again"); input.fireEvent(new javafx.event.ActionEvent()); return null;
            });
            until(() -> mascot.getState() == ElizabethMascot.State.ERROR, "Error sign missing");
            until(() -> mascot.getSignText().contains("try"), "Error sign did not appear");
            fx(() -> {
                check(mascot.getSignText().contains("try"), "Error sign text incorrect");
                TextField input = nodes(stage.getScene().getRoot()).stream().filter(n -> n instanceof TextField).map(n -> (TextField)n).findFirst().orElseThrow();
                input.setText("One more"); input.fireEvent(new javafx.event.ActionEvent()); return null;
            });
            check(ai.thirdStarted.await(10, TimeUnit.SECONDS), "Third request did not start");
            fx(() -> { stage.hide(); check(stage.getScene().lookup("#elizabeth-eyelids").getOpacity() == 0, "Blink did not stop when hidden"); return null; });
            ai.finishThird.countDown();
            until(() -> mascot.getState() == ElizabethMascot.State.ANSWER, "Hidden window lost response");
            fx(() -> { stage.show(); check(mascot.getSignText().equals("Here you go!"), "Reopened sign lost state"); return null; });
            fx(() -> {
                mascot.setState(ElizabethMascot.State.THINKING);
                mascot.setState(ElizabethMascot.State.ANSWER);
                mascot.setState(ElizabethMascot.State.ERROR);
                return null;
            });
            until(() -> mascot.getSignText().contains("try"), "Rapid changes did not show the latest sign");
            check(!changedInView.get(), "Sign wording changed while the sign was visible");
            System.out.println("PASS: idle, request, answer, error and hide/reopen animation states");
        } finally { fx(() -> { stage.close(); return null; }); Platform.exit(); }
    }
}
