package tris.common;

import java.util.regex.Pattern;

/** Costanti del protocollo applicativo (vedi README). Tutti i messaggi sono testo UTF-8 con campi separati da ';'. */
public final class Protocol {
    private Protocol() {}

    public static final int DEFAULT_TCP_PORT = 5000;
    public static final int DEFAULT_UDP_PORT = 5001;
    public static final String SEP = ";";

    // --- TCP: registrazione, login, storico, ricerca partita ---
    public static final String REGISTER = "REGISTER";
    public static final String LOGIN = "LOGIN";
    public static final String HISTORY = "HISTORY";
    public static final String FIND = "FIND";
    public static final String OK = "OK";
    public static final String ERR = "ERR";
    public static final String MATCH = "MATCH";

    // --- UDP: partita ---
    public static final String HELLO = "HELLO";
    public static final String MOVE = "MOVE";
    public static final String QUIT = "QUIT";
    public static final String STATE = "STATE";

    /** Se un giocatore non da' segni di vita per questo tempo (ms) perde per timeout. */
    public static final long TIMEOUT_MS = 10_000;

    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_]{3,16}");

    public static boolean validUsername(String s) {
        return s != null && USERNAME.matcher(s).matches();
    }

    public static boolean validPassword(String s) {
        if (s == null || s.length() < 4 || s.length() > 64) return false;
        for (char c : s.toCharArray()) {
            if (c == ';' || Character.isISOControl(c)) return false;
        }
        return true;
    }
}
