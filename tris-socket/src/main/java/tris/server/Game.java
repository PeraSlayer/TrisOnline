package tris.server;

import java.net.InetSocketAddress;

import tris.common.GameState;
import tris.common.Protocol;

/** Una partita: il server è l'arbitro, valida le mosse e decide l'esito. Tutti i metodi sono thread-safe. */
public class Game {
    private static final int[][] WINNING_LINES = {
            {0, 1, 2}, {3, 4, 5}, {6, 7, 8},
            {0, 3, 6}, {1, 4, 7}, {2, 5, 8},
            {0, 4, 8}, {2, 4, 6}
    };
    private static final long KEEP_AFTER_END_MS = 60_000;

    private final String id;
    private final String[] tokens;
    private final String[] names;
    private final InetSocketAddress[] addrs = new InetSocketAddress[2];
    private final long[] lastSeen = new long[2];
    private final int[] lastSeq = new int[2];
    private final char[] board = "---------".toCharArray();
    private final UserStore store;

    private int turn = 0; // 0 = X, 1 = O
    private int version = 0;
    private String status = GameState.WAITING;
    private String info = "";
    private long finishedAt;
    private boolean dead;

    public Game(String id, String tokenX, String nameX, String tokenO, String nameO, UserStore store) {
        this.id = id;
        this.tokens = new String[] {tokenX, tokenO};
        this.names = new String[] {nameX, nameO};
        this.store = store;
        long now = System.currentTimeMillis();
        lastSeen[0] = now;
        lastSeen[1] = now;
    }

    public String id() {
        return id;
    }

    /** @return 0 (X), 1 (O) oppure -1 se il token non appartiene alla partita. */
    public synchronized int playerIndex(String token) {
        if (token.equals(tokens[0])) {
            return 0;
        }
        if (token.equals(tokens[1])) {
            return 1;
        }
        return -1;
    }

    /** Registra l'indirizzo UDP del giocatore e il suo "segno di vita". Quando ci sono entrambi la partita parte. */
    public synchronized void touch(int playerIndex, InetSocketAddress addr) {
        addrs[playerIndex] = addr;
        lastSeen[playerIndex] = System.currentTimeMillis();
        if (GameState.WAITING.equals(status) && addrs[0] != null && addrs[1] != null) {
            status = GameState.PLAYING;
            version++;
        }
    }

    public synchronized GameState state() {
        char turnSymbol = (turn == 0) ? 'X' : 'O';
        return new GameState(id, version, new String(board), turnSymbol, status, info);
    }

    public synchronized int version() {
        return version;
    }

    public synchronized InetSocketAddress[] addresses() {
        return addrs.clone();
    }

    /** @return null se la mossa è stata accettata (o è un duplicato già applicato), altrimenti il motivo del rifiuto. */
    public synchronized String move(int playerIndex, int cell, int seq) {
        if (!GameState.PLAYING.equals(status)) {
            return "Partita non in corso";
        }
        if (seq <= lastSeq[playerIndex]) {
            return null; // pacchetto duplicato (ritrasmissione): già applicato
        }
        if (turn != playerIndex) {
            return "Non è il tuo turno";
        }
        if (cell < 0 || cell > 8 || board[cell] != '-') {
            return "Mossa non valida";
        }

        char symbol = (playerIndex == 0) ? 'X' : 'O';
        board[cell] = symbol;
        lastSeq[playerIndex] = seq;
        version++;

        if (hasWon(symbol)) {
            String winStatus = (playerIndex == 0) ? GameState.X_WON : GameState.O_WON;
            finish(winStatus, "", true);
        } else if (isBoardFull()) {
            finish(GameState.DRAW, "", true);
        } else {
            turn = (turn == 0) ? 1 : 0;
        }
        return null;
    }

    /** Il giocatore abbandona (o va in timeout): vince l'altro. */
    public synchronized void forfeit(int playerIndex, String reason) {
        if (!GameState.WAITING.equals(status) && !GameState.PLAYING.equals(status)) {
            return;
        }
        boolean started = GameState.PLAYING.equals(status);
        version++;
        String winStatus = (playerIndex == 0) ? GameState.O_WON : GameState.X_WON;
        finish(winStatus, reason, started);
    }

    /** @return true se lo stato è cambiato (qualcuno è andato in timeout). */
    public synchronized boolean checkTimeouts(long now) {
        if (dead || GameState.isFinal(status)) {
            return false;
        }
        boolean stale0 = now - lastSeen[0] > Protocol.TIMEOUT_MS;
        boolean stale1 = now - lastSeen[1] > Protocol.TIMEOUT_MS;
        if (stale0 && stale1) {
            dead = true;
            return false;
        }
        if (stale0) {
            forfeit(0, "TIMEOUT");
            return true;
        }
        if (stale1) {
            forfeit(1, "TIMEOUT");
            return true;
        }
        return false;
    }

    public synchronized boolean removable(long now) {
        return dead || (GameState.isFinal(status) && now - finishedAt > KEEP_AFTER_END_MS);
    }

    private void finish(String newStatus, String newInfo, boolean record) {
        status = newStatus;
        info = newInfo;
        finishedAt = System.currentTimeMillis();
        if (record) {
            String result;
            if (GameState.X_WON.equals(newStatus)) {
                result = "X";
            } else if (GameState.O_WON.equals(newStatus)) {
                result = "O";
            } else {
                result = "DRAW";
            }
            store.addGame(names[0], names[1], result);
        }
        String note = newInfo.isEmpty() ? "" : " [" + newInfo + "]";
        Log.info("GAME", id + " (" + names[0] + " vs " + names[1] + ") -> " + newStatus + note);
    }

    private boolean isBoardFull() {
        for (char cell : board) {
            if (cell == '-') {
                return false;
            }
        }
        return true;
    }

    private boolean hasWon(char symbol) {
        for (int[] line : WINNING_LINES) {
            if (board[line[0]] == symbol && board[line[1]] == symbol && board[line[2]] == symbol) {
                return true;
            }
        }
        return false;
    }
}
