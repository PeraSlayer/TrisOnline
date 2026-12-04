package tris.server;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import tris.common.MatchInfo;

/** Gestisce sessioni (token), coda di matchmaking e partite in corso. */
public class GameManager {

    /**
     * Richiesta di partita in attesa di un avversario.
     * La classe TcpServer controlla periodicamente se è stato assegnato un match o se la ricerca è stata annullata.
     */
    public static class Ticket {
        private final String token;
        private final String user;
        private MatchInfo match;
        private boolean cancelled;

        Ticket(String token, String user) {
            this.token = token;
            this.user = user;
        }

        public String user() {
            return user;
        }

        synchronized void assignMatch(MatchInfo match) {
            this.match = match;
        }

        synchronized void cancel() {
            if (match == null) {
                cancelled = true;
            }
        }

        public synchronized MatchInfo getMatch() {
            return match;
        }

        public synchronized boolean isDone() {
            return match != null || cancelled;
        }
    }

    private final UserStore store;
    private final int udpPort;
    private final Map<String, String> sessions = new ConcurrentHashMap<>(); // token -> username
    private final Map<String, Game> games = new ConcurrentHashMap<>();
    private Ticket waitingTicket; // protetto da "this"

    public GameManager(UserStore store, int udpPort) {
        this.store = store;
        this.udpPort = udpPort;
    }

    /** Crea una nuova sessione di login, invalidando eventuali sessioni precedenti dello stesso utente. */
    public String createSession(String user) {
        sessions.values().removeIf(existingUser -> existingUser.equalsIgnoreCase(user));
        String token = UUID.randomUUID().toString().replace("-", "");
        sessions.put(token, user);
        return token;
    }

    public String userOf(String token) {
        return token == null ? null : sessions.get(token);
    }

    public Game game(String id) {
        return games.get(id);
    }

    public Collection<Game> allGames() {
        return games.values();
    }

    public void remove(String id) {
        games.remove(id);
    }

    /** Mette in coda il giocatore; se c'è già qualcuno in attesa, crea subito la partita. */
    public synchronized Ticket findMatch(String token) {
        String user = userOf(token);
        if (user == null) {
            throw new IllegalStateException("Sessione non valida, rifai il login");
        }
        if (waitingTicket != null && waitingTicket.isDone()) {
            waitingTicket = null;
        }
        if (waitingTicket != null && waitingTicket.user().equalsIgnoreCase(user)) {
            throw new IllegalStateException("Sei già in coda per una partita");
        }

        Ticket newTicket = new Ticket(token, user);
        if (waitingTicket == null) {
            waitingTicket = newTicket;
            return newTicket;
        }

        // Chi era già in attesa gioca con la X, il nuovo arrivato con la O
        Ticket firstPlayer = waitingTicket;
        waitingTicket = null;

        String gameId = UUID.randomUUID().toString().substring(0, 8);
        games.put(gameId, new Game(gameId, firstPlayer.token, firstPlayer.user, token, user, store));
        Log.info("MATCH", gameId + ": " + firstPlayer.user + " (X) vs " + user + " (O)");

        firstPlayer.assignMatch(new MatchInfo(gameId, 'X', user, udpPort));
        newTicket.assignMatch(new MatchInfo(gameId, 'O', firstPlayer.user, udpPort));
        return newTicket;
    }

    public synchronized void cancel(Ticket ticket) {
        if (waitingTicket == ticket) {
            waitingTicket = null;
        }
        ticket.cancel();
    }
}
