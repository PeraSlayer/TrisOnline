package tris.client;

import java.util.concurrent.Callable;
import java.util.function.Consumer;

import javafx.application.Platform;

/** Esegue il lavoro di rete fuori dal thread JavaFX e riporta il risultato sul thread grafico. */
final class Async {
    private Async() {}

    static <T> void run(Callable<T> work, Consumer<T> onSuccess, Consumer<Exception> onError) {
        Thread t = new Thread(() -> {
            try {
                T result = work.call();
                Platform.runLater(() -> onSuccess.accept(result));
            } catch (Exception e) {
                Platform.runLater(() -> onError.accept(e));
            }
        }, "async-net");
        t.setDaemon(true);
        t.start();
    }
}
