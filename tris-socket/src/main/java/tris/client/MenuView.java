package tris.client;

import java.util.List;
import java.util.function.Function;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/** Menu principale: ricerca di una nuova partita e storico delle partite giocate. */
public class MenuView extends BorderPane {
    private final ClientApp app;
    private final Session session;

    private final Button findBtn = new Button("Cerca partita");
    private final Button cancelBtn = new Button("Annulla");
    private final ProgressIndicator spinner = new ProgressIndicator();
    private final Label searchStatus = new Label();
    private final Label historyStatus = new Label();
    private final TableView<HistoryEntry> table = new TableView<>();

    private int searchId = 0;

    public MenuView(ClientApp app, Session session) {
        this.app = app;
        this.session = session;

        setTop(buildTopBar());

        VBox playCard = buildPlayCard();
        VBox historyCard = buildHistoryCard();

        VBox center = new VBox(16, playCard, historyCard);
        center.setPadding(new Insets(12, 24, 24, 24));
        VBox.setVgrow(historyCard, Priority.ALWAYS);
        setCenter(center);

        loadHistory();
    }

    private HBox buildTopBar() {
        Label hello = new Label("Ciao, " + session.username() + "!");
        hello.getStyleClass().add("title-small");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button logoutBtn = new Button("Esci");
        logoutBtn.setOnAction(event -> {
            cancelSearch();
            app.showLogin();
        });

        HBox topBar = new HBox(12, hello, spacer, logoutBtn);
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setPadding(new Insets(20, 24, 4, 24));
        return topBar;
    }

    private VBox buildPlayCard() {
        Label playTitle = new Label("Nuova partita");
        playTitle.getStyleClass().add("section");

        findBtn.getStyleClass().add("primary");
        findBtn.setOnAction(event -> startSearch());
        cancelBtn.setOnAction(event -> cancelSearch());

        spinner.setPrefSize(26, 26);
        hideWhenInvisible(spinner);
        hideWhenInvisible(cancelBtn);
        hideWhenInvisible(searchStatus);

        HBox searchRow = new HBox(10, findBtn, spinner, searchStatus, cancelBtn);
        searchRow.setAlignment(Pos.CENTER_LEFT);

        VBox playCard = new VBox(12, playTitle, searchRow);
        playCard.getStyleClass().add("card");
        setSearching(false);
        return playCard;
    }

    private VBox buildHistoryCard() {
        Label historyTitle = new Label("Le tue partite");
        historyTitle.getStyleClass().add("section");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button refreshBtn = new Button("Aggiorna");
        refreshBtn.setOnAction(event -> loadHistory());

        HBox historyHeader = new HBox(10, historyTitle, spacer, refreshBtn);
        historyHeader.setAlignment(Pos.CENTER_LEFT);

        table.setPlaceholder(new Label("Nessuna partita giocata."));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(createColumn("Data", 150, HistoryEntry::time));
        table.getColumns().add(createColumn("Avversario", 160, HistoryEntry::opponent));
        table.getColumns().add(createColumn("Tu", 50, HistoryEntry::symbol));
        table.getColumns().add(createOutcomeColumn());

        historyStatus.getStyleClass().add("error");
        VBox historyCard = new VBox(10, historyHeader, table, historyStatus);
        historyCard.getStyleClass().add("card");
        VBox.setVgrow(table, Priority.ALWAYS);
        return historyCard;
    }

    private TableColumn<HistoryEntry, String> createOutcomeColumn() {
        TableColumn<HistoryEntry, String> column = createColumn("Esito", 110, HistoryEntry::outcome);
        column.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String outcome, boolean empty) {
                super.updateItem(outcome, empty);
                getStyleClass().removeAll("win", "loss", "draw");
                setText(empty ? null : outcome);
                if (!empty && outcome != null) {
                    if ("VITTORIA".equals(outcome)) {
                        getStyleClass().add("win");
                    } else if ("SCONFITTA".equals(outcome)) {
                        getStyleClass().add("loss");
                    } else {
                        getStyleClass().add("draw");
                    }
                }
            }
        });
        return column;
    }

    private static TableColumn<HistoryEntry, String> createColumn(
            String title, double width, Function<HistoryEntry, String> valueGetter) {
        TableColumn<HistoryEntry, String> column = new TableColumn<>(title);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(valueGetter.apply(cell.getValue())));
        return column;
    }

    private static void hideWhenInvisible(Node node) {
        node.managedProperty().bind(node.visibleProperty());
    }

    private void setSearching(boolean searching) {
        findBtn.setDisable(searching);
        spinner.setVisible(searching);
        cancelBtn.setVisible(searching);
        searchStatus.setVisible(searching);
        if (searching) {
            searchStatus.setText("In attesa di un avversario...");
        }
    }

    private void startSearch() {
        int currentSearchId = ++searchId;
        session.api().prepareFind();
        historyStatus.setText("");
        setSearching(true);

        Async.run(() -> session.api().findMatch(session.token()),
                match -> {
                    if (currentSearchId == searchId) {
                        app.showGame(session, match);
                    }
                },
                error -> {
                    if (currentSearchId != searchId) {
                        return;
                    }
                    setSearching(false);
                    historyStatus.setText(error.getMessage());
                });
    }

    private void cancelSearch() {
        searchId++;
        session.api().cancelFind();
        setSearching(false);
    }

    private void loadHistory() {
        Async.run(() -> session.api().history(session.token()),
                (List<HistoryEntry> entries) -> {
                    historyStatus.setText("");
                    table.setItems(FXCollections.observableArrayList(entries));
                },
                error -> historyStatus.setText(error.getMessage()));
    }
}
