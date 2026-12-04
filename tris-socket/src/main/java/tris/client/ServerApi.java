package tris.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import tris.common.MatchInfo;
import tris.common.Protocol;

/** Client TCP: registrazione, login, storico partite e ricerca avversario. */
public class ServerApi {
    private static final int CONNECT_TIMEOUT_MS = 3000;
    private static final int READ_TIMEOUT_MS = 5000;

    /** Errore logico restituito dal server (ERR;messaggio). */
    public static class ServerException extends IOException {
        private static final long serialVersionUID = 1L;

        public ServerException(String message) {
            super(message);
        }
    }

    private final String host;
    private final int port;

    private final Object findLock = new Object();
    private Socket findSocket;
    private boolean findCancelled;

    /** @param hostText "localhost", "192.168.1.10" oppure "host:porta" */
    public ServerApi(String hostText) {
        String parsedHost = (hostText == null || hostText.isBlank()) ? "localhost" : hostText.trim();
        int parsedPort = Protocol.DEFAULT_TCP_PORT;
        int colonIndex = parsedHost.lastIndexOf(':');
        if (colonIndex > 0) {
            try {
                parsedPort = Integer.parseInt(parsedHost.substring(colonIndex + 1));
                parsedHost = parsedHost.substring(0, colonIndex);
            } catch (NumberFormatException ignored) {
                // Lascia l'indirizzo così com'è
            }
        }
        this.host = parsedHost;
        this.port = parsedPort;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public void register(String user, String pass) throws IOException {
        sendCommand(String.join(Protocol.SEP, Protocol.REGISTER, user, pass));
    }

    public Session login(String user, String pass) throws IOException {
        String[] parts = sendCommand(String.join(Protocol.SEP, Protocol.LOGIN, user, pass));
        if (parts.length < 3) {
            throw new IOException("Risposta non valida dal server");
        }
        // Risposta attesa: OK;token;username
        return new Session(this, parts[2], parts[1]);
    }

    public List<HistoryEntry> history(String token) throws IOException {
        String[] parts = sendCommand(Protocol.HISTORY + Protocol.SEP + token);
        List<HistoryEntry> entries = new ArrayList<>();
        if (parts.length > 1 && !parts[1].isEmpty()) {
            for (String row : parts[1].split("\\|")) {
                String[] columns = row.split(",", -1);
                if (columns.length == 4) {
                    entries.add(new HistoryEntry(columns[0], columns[1], columns[2], columns[3]));
                }
            }
        }
        return entries;
    }

    /** Prepara una nuova ricerca partita (da chiamare prima di avviare findMatch in background). */
    public void prepareFind() {
        synchronized (findLock) {
            findCancelled = false;
        }
    }

    /**
     * Richiede una partita al server e resta in attesa finché non arriva un avversario.
     * Metodo bloccante: va chiamato fuori dal thread JavaFX.
     */
    public MatchInfo findMatch(String token) throws IOException {
        Socket socket = new Socket();
        synchronized (findLock) {
            if (findCancelled) {
                throw new IOException("Ricerca annullata");
            }
            findSocket = socket;
        }

        try (socket) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            PrintWriter out = writer(socket);
            BufferedReader in = reader(socket);
            out.println(Protocol.FIND + Protocol.SEP + token);

            String response = in.readLine();
            if (response == null) {
                boolean cancelled;
                synchronized (findLock) {
                    cancelled = findCancelled;
                }
                throw new IOException(cancelled ? "Ricerca annullata" : "Il server ha chiuso la connessione");
            }
            if (response.startsWith(Protocol.ERR + Protocol.SEP)) {
                String[] parts = response.split(Protocol.SEP, 2);
                throw new ServerException(parts.length > 1 ? parts[1] : "Errore sconosciuto");
            }
            return MatchInfo.parse(response);
        } finally {
            synchronized (findLock) {
                if (findSocket == socket) {
                    findSocket = null;
                }
            }
        }
    }

    /** Annulla la ricerca partita chiudendo il socket TCP aperto. */
    public void cancelFind() {
        Socket socketToClose;
        synchronized (findLock) {
            findCancelled = true;
            socketToClose = findSocket;
        }
        if (socketToClose != null) {
            try {
                socketToClose.close();
            } catch (IOException ignored) {
                // Socket già chiuso
            }
        }
    }

    /** Invia un comando breve (REGISTER, LOGIN, HISTORY), verifica OK/ERR e restituisce tutti i campi. */
    private String[] sendCommand(String line) throws IOException {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), CONNECT_TIMEOUT_MS);
            socket.setSoTimeout(READ_TIMEOUT_MS);
            PrintWriter out = writer(socket);
            BufferedReader in = reader(socket);
            out.println(line);

            String response = in.readLine();
            if (response == null) {
                throw new IOException("Il server ha chiuso la connessione");
            }
            String[] parts = response.split(Protocol.SEP, -1);
            if (Protocol.ERR.equals(parts[0])) {
                throw new ServerException(parts.length > 1 ? parts[1] : "Errore sconosciuto");
            }
            if (!Protocol.OK.equals(parts[0])) {
                throw new IOException("Risposta non valida dal server");
            }
            return parts;
        } catch (ServerException e) {
            throw e;
        } catch (IOException e) {
            throw new IOException("Impossibile comunicare con il server " + host + ":" + port, e);
        }
    }

    private static PrintWriter writer(Socket socket) throws IOException {
        return new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
    }

    private static BufferedReader reader(Socket socket) throws IOException {
        return new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
    }
}
