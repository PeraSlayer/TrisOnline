package tris.client;

/** Una riga dello storico partite. outcome: VITTORIA / SCONFITTA / PAREGGIO */
public record HistoryEntry(String time, String opponent, String symbol, String outcome) {}
