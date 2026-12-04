package tris.client;

import javafx.geometry.Insets;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

public class LoginView extends StackPane {

    public LoginView(ClientApp app) {
        Label title = new Label("Tris in rete");
        title.getStyleClass().add("title");
        Label subtitle = new Label("Accedi per giocare");
        subtitle.getStyleClass().add("subtitle");

        TextField serverField = new TextField(ClientApp.serverText);
        serverField.setPromptText("localhost  oppure  192.168.1.10  (opz. :porta)");
        TextField usernameField = new TextField();
        usernameField.setPromptText("Username");
        PasswordField passwordField = new PasswordField();
        passwordField.setPromptText("Password");

        Label errorLabel = new Label();
        errorLabel.getStyleClass().add("error");
        errorLabel.setWrapText(true);

        Button loginBtn = new Button("Accedi");
        loginBtn.getStyleClass().add("primary");
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        loginBtn.setDefaultButton(true);

        Button registerLink = new Button("Non hai un account? Registrati");
        registerLink.getStyleClass().add("link");

        loginBtn.setOnAction(event -> {
            String username = usernameField.getText().trim();
            String password = passwordField.getText();
            if (username.isEmpty() || password.isEmpty()) {
                errorLabel.setText("Inserisci username e password.");
                return;
            }
            ClientApp.serverText = serverField.getText().trim();
            errorLabel.setText("");
            loginBtn.setDisable(true);
            ServerApi api = new ServerApi(ClientApp.serverText);
            Async.run(() -> api.login(username, password),
                    app::showMenu,
                    error -> {
                        errorLabel.setText(error.getMessage());
                        loginBtn.setDisable(false);
                    });
        });

        registerLink.setOnAction(event -> {
            ClientApp.serverText = serverField.getText().trim();
            app.showRegister();
        });

        VBox card = new VBox(10, title, subtitle,
                new Label("Server"), serverField,
                new Label("Username"), usernameField,
                new Label("Password"), passwordField,
                loginBtn, errorLabel, registerLink);
        card.getStyleClass().add("card");
        card.setMaxWidth(380);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        card.setPadding(new Insets(28));
        getChildren().add(card);
    }
}
