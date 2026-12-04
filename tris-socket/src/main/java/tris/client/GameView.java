package tris.client;

import java.io.IOException;

import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import tris.common.GameState;
import tris.common.MatchInfo;

/** Schermata di gioco. La partita viaggia su UDP; il server è l'arbitro, la UI mostra solo lo stato ricevuto. */
public class GameView extends StackPane {
    private final ClientApp app;
    private final Session session;
    private final MatchInfo match;

    private final Button[] cells = new Button[9];
    private final Label statusLabel = new Label("Connessione alla partita...");
    private final Label noteLabel = new Label();
    private final Button leaveBtn = new Button("Abbandona");

    private UdpGameClient client;
    private GameState currentState;

    public GameView(ClientApp app, Session session, MatchInfo match) {
        this.app = app;
        this.session = session;
        this.match = match;

        Label mySymbolLabel = new Label("Tu sei " + match.symbol());
        mySymbolLabel.getStyleClass().addAll("title-small", match.symbol() == 'X' ? "x" : "o");

        Label opponentLabel = new Label("Avversario: " + match.opponent());
        opponentLabel.getStyleClass().add("subtitle");

        statusLabel.getStyleClass().add("section");
        statusLabel.setWrapText(true);

        noteLabel.getStyleClass().add("subtitle");
        noteLabel.setWrapText(true);
        noteLabel.visibleProperty().bind(noteLabel.textProperty().isNotEmpty());
        noteLabel.managedProperty().bind(noteLabel.visibleProperty());

        GridPane boardGrid = new GridPane();
        boardGrid.setHgap(8);
        boardGrid.setVgap(8);
        boardGrid.setAlignment(Pos.CENTER);
        for (int i = 0; i < 9; i++) {
            Button cellButton = new Button();
            cellButton.getStyleClass().add("cell");
            cellButton.setPrefSize(110, 110);
            int cellIndex = i;
            cellButton.setOnAction(event -> onCellClicked(cellIndex));
            cells[i] = cellButton;
            boardGrid.add(cellButton, i % 3, i / 3);
        }

        leaveBtn.setOnAction(event -> app.showMenu(session));

        VBox card = new VBox(12, mySymbolLabel, opponentLabel, statusLabel, boardGrid, noteLabel, leaveBtn);
        card.setAlignment(Pos.CENTER);
        card.getStyleClass().add("card");
        card.setMaxWidth(440);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setPadding(new Insets(28));
        getChildren().add(card);
    }

    /** Apre il socket UDP e comincia a dialogare col server. */
    public void start() {
        try {
            client = new UdpGameClient(
                    session.api().host(),
                    match.udpPort(),
                    match.gameId(),
                    session.token(),
                    newState -> Platform.runLater(() -> onStateReceived(newState)),
                    errorMessage -> Platform.runLater(() -> noteLabel.setText(errorMessage))
            );
            client.start();
        } catch (IOException e) {
            statusLabel.setText("Errore di rete UDP");
            noteLabel.setText(e.getMessage());
        }
    }

    /** Chiamato anche alla chiusura della finestra: se la partita è in corso conta come abbandono. */
    public void shutdown() {
        if (client == null) {
            return;
        }
        if (currentState == null || !currentState.finished()) {
            client.quit();
        }
        client.close();
        client = null;
    }

    private void onCellClicked(int cellIndex) {
        if (client == null || currentState == null || !GameState.PLAYING.equals(currentState.status())) {
            return;
        }
        if (currentState.turn() != match.symbol() || currentState.board().charAt(cellIndex) != '-') {
            return;
        }
        noteLabel.setText("");
        client.sendMove(cellIndex);
    }

    private void onStateReceived(GameState newState) {
        currentState = newState;
        char mySymbol = match.symbol();
        boolean playing = GameState.PLAYING.equals(newState.status());
        boolean myTurn = playing && newState.turn() == mySymbol;

        for (int i = 0; i < 9; i++) {
            char cellValue = newState.board().charAt(i);
            Button cellButton = cells[i];
            cellButton.setText(cellValue == '-' ? "" : String.valueOf(cellValue));
            cellButton.getStyleClass().removeAll("x", "o", "playable");
            if (cellValue == 'X') {
                cellButton.getStyleClass().add("x");
            } else if (cellValue == 'O') {
                cellButton.getStyleClass().add("o");
            }
            if (myTurn && cellValue == '-') {
                cellButton.getStyleClass().add("playable");
            }
        }

        updateStatusLabels(newState, mySymbol, myTurn);

        if (newState.finished()) {
            leaveBtn.setText("Torna al menu");
            if (client != null) {
                // Partita finita: non serve più scambiare pacchetti
                client.close();
                client = null;
            }
        } else {
            leaveBtn.setText("Abbandona");
        }
    }

    private void updateStatusLabels(GameState state, char mySymbol, boolean myTurn) {
        switch (state.status()) {
            case GameState.WAITING -> statusLabel.setText("In attesa che " + match.opponent() + " si colleghi...");
            case GameState.PLAYING -> statusLabel.setText(myTurn ? "Tocca a te!" : "Turno di " + match.opponent() + "...");
            case GameState.DRAW -> statusLabel.setText("Pareggio!");
            default -> {
                char winner = GameState.X_WON.equals(state.status()) ? 'X' : 'O';
                boolean iWon = (winner == mySymbol);
                statusLabel.setText(iWon ? "Hai vinto!" : "Hai perso");
                if ("FORFEIT".equals(state.info())) {
                    noteLabel.setText(iWon ? "L'avversario ha abbandonato la partita." : "Hai abbandonato la partita.");
                } else if ("TIMEOUT".equals(state.info())) {
                    noteLabel.setText(iWon ? "L'avversario si è disconnesso (timeout)." : "Timeout di connessione.");
                }
            }
        }
    }
}
