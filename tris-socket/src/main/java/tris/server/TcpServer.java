package tris.server;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;

import tris.common.MatchInfo;
import tris.common.Protocol;

/**
 * Server TCP: gestisce registrazione, login, storico partite e ricerca avversario.
 * Ogni richiesta usa una connessione breve (una riga in ingresso, una riga di risposta),
 * tranne FIND che resta aperta finché non si trova un avversario o il client si disconnette.
 */
public class TcpServer {
    private final ServerSocket serverSocket;
    private final GameManager gameManager;
    private final UserStore store;

    public TcpServer(int port, GameManager gameManager, UserStore store) throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.gameManager = gameManager;
        this.store = store;
    }

    public void start() {
        Thread acceptThread = new Thread(this::acceptLoop, "tcp-server");
        acceptThread.start();
    }

    private void acceptLoop() {
        while (!serverSocket.isClosed()) {
            try {
                Socket clientSocket = serverSocket.accept();
                Thread clientThread = new Thread(() -> handleClient(clientSocket), "tcp-client");
                clientThread.setDaemon(true);
                clientThread.start();
            } catch (IOException e) {
                if (!serverSocket.isClosed()) {
                    Log.info("TCP", "Errore accept: " + e.getMessage());
                }
            }
        }
    }

    private void handleClient(Socket socket) {
        try (socket) {
            socket.setSoTimeout(10_000);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                    new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);

            String line = in.readLine();
            if (line == null) {
                return;
            }

            String[] parts = line.split(Protocol.SEP, -1);
            switch (parts[0]) {
                case Protocol.REGISTER -> out.println(register(parts));
                case Protocol.LOGIN -> out.println(login(parts));
                case Protocol.HISTORY -> out.println(history(parts));
                case Protocol.FIND -> find(parts, socket, in, out);
                default -> out.println("ERR;Comando sconosciuto");
            }
        } catch (IOException e) {
            Log.info("TCP", "Connessione interrotta: " + e.getMessage());
        }
    }

    private String register(String[] parts) {
        if (parts.length < 3) {
            return "ERR;Richiesta non valida";
        }
        String username = parts[1];
        String password = parts[2];
        if (!Protocol.validUsername(username)) {
            return "ERR;Username non valido (3-16 caratteri: lettere, numeri, _)";
        }
        if (!Protocol.validPassword(password)) {
            return "ERR;Password non valida (4-64 caratteri, senza ';')";
        }
        try {
            if (!store.register(username, password)) {
                return "ERR;Username già in uso";
            }
        } catch (IOException e) {
            Log.info("TCP", "Errore di salvataggio: " + e.getMessage());
            return "ERR;Errore interno del server";
        }
        Log.info("TCP", "REGISTER " + username);
        return Protocol.OK;
    }

    private String login(String[] parts) {
        if (parts.length < 3) {
            return "ERR;Richiesta non valida";
        }
        String username = store.check(parts[1], parts[2]);
        if (username == null) {
            Log.info("TCP", "LOGIN fallito per " + parts[1]);
            return "ERR;Username o password errati";
        }
        Log.info("TCP", "LOGIN " + username);
        return Protocol.OK + Protocol.SEP + gameManager.createSession(username) + Protocol.SEP + username;
    }

    private String history(String[] parts) {
        String username = parts.length < 2 ? null : gameManager.userOf(parts[1]);
        if (username == null) {
            return "ERR;Sessione non valida, rifai il login";
        }
        return Protocol.OK + Protocol.SEP + store.history(username);
    }

    private void find(String[] parts, Socket socket, BufferedReader in, PrintWriter out) throws IOException {
        if (parts.length < 2) {
            out.println("ERR;Richiesta non valida");
            return;
        }
        GameManager.Ticket ticket;
        try {
            ticket = gameManager.findMatch(parts[1]);
        } catch (IllegalStateException e) {
            out.println("ERR;" + e.getMessage());
            return;
        }
        Log.info("TCP", "FIND " + ticket.user() + " in attesa di un avversario");

        // Controlla ogni 200 ms se è arrivato un avversario o se il client ha chiuso la connessione
        socket.setSoTimeout(200);
        while (!ticket.isDone()) {
            try {
                if (in.read() == -1) {
                    gameManager.cancel(ticket);
                    Log.info("TCP", "FIND annullato da " + ticket.user());
                    return;
                }
            } catch (SocketTimeoutException e) {
                // Nessun dato dal client: continua ad aspettare
            } catch (IOException e) {
                gameManager.cancel(ticket);
                return;
            }
        }

        MatchInfo match = ticket.getMatch();
        if (match != null) {
            out.println(match.toMessage());
        }
    }
}
