package tris.client;

import javafx.application.Application;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Stage;
import tris.common.MatchInfo;

/** Finestra principale: gestisce il passaggio tra login, registrazione, menu e partita. */
public class ClientApp extends Application {
    /** Ultimo server digitato (condiviso tra login e registrazione). */
    static String serverText = "localhost";

    private Stage stage;
    private Scene scene;
    private GameView currentGame;

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        stage.setTitle("Tris in rete");
        stage.setMinWidth(680);
        stage.setMinHeight(620);
        stage.setOnCloseRequest(e -> leaveGame());
        showLogin();
        stage.show();
    }

    void showLogin() {
        leaveGame();
        show(new LoginView(this));
    }

    void showRegister() {
        show(new RegisterView(this));
    }

    void showMenu(Session session) {
        leaveGame();
        show(new MenuView(this, session));
    }

    void showGame(Session session, MatchInfo match) {
        leaveGame();
        currentGame = new GameView(this, session, match);
        show(currentGame);
        currentGame.start();
    }

    private void leaveGame() {
        if (currentGame != null) {
            currentGame.shutdown();
            currentGame = null;
        }
    }

    private void show(Parent root) {
        if (scene == null) {
            scene = new Scene(root, 760, 640);
            scene.getStylesheets().add(getClass().getResource("/style.css").toExternalForm());
            stage.setScene(scene);
        } else {
            scene.setRoot(root);
        }
    }
}
