package tris.common;

/** Risposta TCP alla ricerca partita: MATCH;gameId;simbolo;avversario;portaUdp */
public record MatchInfo(String gameId, char symbol, String opponent, int udpPort) {

    public String toMessage() {
        return String.join(Protocol.SEP, Protocol.MATCH, gameId, String.valueOf(symbol), opponent, String.valueOf(udpPort));
    }

    public static MatchInfo parse(String line) {
        String[] p = line.split(Protocol.SEP, -1);
        if (p.length < 5 || !Protocol.MATCH.equals(p[0])) {
            throw new IllegalArgumentException("Risposta non valida: " + line);
        }
        return new MatchInfo(p[1], p[2].charAt(0), p[3], Integer.parseInt(p[4]));
    }
}
