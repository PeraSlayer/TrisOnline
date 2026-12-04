package tris.common;

/**
 * Stato completo della partita, inviato dal server via UDP:
 * STATE;gameId;versione;board;turno;status;info
 * La "versione" cresce a ogni cambiamento: serve a scartare pacchetti vecchi o duplicati.
 */
public record GameState(String gameId, int version, String board, char turn, String status, String info) {

    public static final String WAITING = "WAITING";
    public static final String PLAYING = "PLAYING";
    public static final String X_WON = "X_WON";
    public static final String O_WON = "O_WON";
    public static final String DRAW = "DRAW";

    public static boolean isFinal(String status) {
        return X_WON.equals(status) || O_WON.equals(status) || DRAW.equals(status);
    }

    public boolean finished() {
        return isFinal(status);
    }

    public String toMessage() {
        return String.join(Protocol.SEP, Protocol.STATE, gameId, String.valueOf(version), board,
                String.valueOf(turn), status, info);
    }

    public static GameState parse(String msg) {
        String[] p = msg.split(Protocol.SEP, -1);
        if (p.length < 7 || !Protocol.STATE.equals(p[0])) {
            throw new IllegalArgumentException("STATE non valido: " + msg);
        }
        return new GameState(p[1], Integer.parseInt(p[2]), p[3], p[4].charAt(0), p[5], p[6]);
    }
}
