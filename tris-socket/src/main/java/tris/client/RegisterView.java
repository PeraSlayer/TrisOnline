package tris.client;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import tris.common.Protocol;

public class RegisterView extends StackPane {

    public RegisterView(ClientApp app) {
        Label title = new Label("Registrazione");
        title.getStyleClass().add("title");
        Label subtitle = new Label("Crea un account per giocare");
        subtitle.getStyleClass().add("subtitle");

        TextField serverField = new TextField(ClientApp.serverText);
        TextField usernameField = new TextField();
        usernameField.setPromptText("3-16 caratteri: lettere, numeri, _");
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Almeno 4 caratteri");
        PasswordField confirmField = new PasswordField();
        confirmField.setPromptText("Ripeti la password");

        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("error");
        errorLabel.setWrapText(true);

        Button registerBtn = new Button("Registrati");
        registerBtn.getStyleClass().add("primary");
        registerBtn.setMaxWidth(Double.MAX_VALUE);
        registerBtn.setDefaultButton(true);

        Button backLink = new Button("Hai già un account? Accedi");
        backLink.getStyleClass().add("link");

        registerBtn.setOnAction(event -> {
            String username = usernameField.getText().trim();
            String password = passwordField.getText();
            if (!Protocol.validUsername(username)) {
                errorLabel.setText("Username non valido: 3-16 caratteri tra lettere, numeri e _.");
                return;
            }
            if (!Protocol.validPassword(password)) {
                errorLabel.setText("Password non valida: da 4 a 64 caratteri, senza il carattere ';'.");
                return;
            }
            if (!password.equals(confirmField.getText())) {
                errorLabel.setText("Le due password non coincidono.");
                return;
            }
            ClientApp.serverText = serverField.getText().trim();
            errorLabel.setText("");
            registerBtn.setDisable(true);
            ServerApi api = new ServerApi(ClientApp.serverText);
            // Registrazione via TCP, poi login automatico
            Async.run(() -> {
                        api.register(username, password);
                        return api.login(username, password);
                    },
                    app::showMenu,
                    error -> {
                        errorLabel.setText(error.getMessage());
                        registerBtn.setDisable(false);
                    });
        });

        backLink.setOnAction(event -> {
            ClientApp.serverText = serverField.getText().trim();
            app.showLogin();
        });

        VBox card = new VBox(10, title, subtitle,
                new Label("Server"), serverField,
                new Label("Username"), usernameField,
                new Label("Password"), passwordField,
                new Label("Conferma password"), confirmField,
                registerBtn, errorLabel, backLink);
        card.getStyleClass().add("card");
        card.setMaxWidth(380);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setPadding(new Insets(28));
        getChildren().add(card);
    }
}
