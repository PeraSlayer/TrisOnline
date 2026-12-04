package tris.server;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Archivio su file di utenti (users.db) e partite concluse (games.db).
 * Le password sono salvate come SHA-256(salt + password) con salt casuale.
 */
public class UserStore {
    private record Account(String name, String salt, String hash) {}

    private record GameRecord(String time, String playerX, String playerO, String result) {}

    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final int HISTORY_LIMIT = 30;

    private final Path usersFile;
    private final Path gamesFile;
    private final Map<String, Account> accounts = new HashMap<>();
    private final List<GameRecord> games = new ArrayList<>();
    private final SecureRandom random = new SecureRandom();

    public UserStore(Path dir) throws IOException {
        Files.createDirectories(dir);
        usersFile = dir.resolve("users.db");
        gamesFile = dir.resolve("games.db");

        if (Files.exists(usersFile)) {
            for (String line : Files.readAllLines(usersFile, StandardCharsets.UTF_8)) {
                String[] parts = line.split(";");
                if (parts.length == 3) {
                    accounts.put(parts[0].toLowerCase(), new Account(parts[0], parts[1], parts[2]));
                }
            }
        }
        if (Files.exists(gamesFile)) {
            for (String line : Files.readAllLines(gamesFile, StandardCharsets.UTF_8)) {
                String[] parts = line.split(";");
                if (parts.length == 4) {
                    games.add(new GameRecord(parts[0], parts[1], parts[2], parts[3]));
                }
            }
        }
    }

    /** @return false se lo username esiste già (il confronto ignora maiuscole/minuscole). */
    public synchronized boolean register(String user, String pass) throws IOException {
        String key = user.toLowerCase();
        if (accounts.containsKey(key)) {
            return false;
        }
        byte[] saltBytes = new byte[16];
        random.nextBytes(saltBytes);
        String salt = HexFormat.of().formatHex(saltBytes);
        Account account = new Account(user, salt, hash(salt, pass));

        String row = account.name() + ";" + account.salt() + ";" + account.hash() + "\n";
        Files.writeString(usersFile, row, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        accounts.put(key, account);
        return true;
    }

    /** @return lo username (come registrato) se le credenziali sono corrette, altrimenti null. */
    public synchronized String check(String user, String pass) {
        Account account = accounts.get(user.toLowerCase());
        if (account == null) {
            return null;
        }
        byte[] computedHash = hash(account.salt(), pass).getBytes(StandardCharsets.UTF_8);
        byte[] savedHash = account.hash().getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(computedHash, savedHash) ? account.name() : null;
    }

    /** result: "X", "O" oppure "DRAW". */
    public synchronized void addGame(String playerX, String playerO, String result) {
        GameRecord record = new GameRecord(LocalDateTime.now().format(TIME_FORMAT), playerX, playerO, result);
        games.add(record);
        try {
            String row = String.join(";", record.time(), record.playerX(), record.playerO(), record.result()) + "\n";
            Files.writeString(gamesFile, row, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            Log.info("STORE", "Impossibile salvare la partita: " + e.getMessage());
        }
    }

    /** Storico dell'utente, dal più recente: "data,avversario,simbolo,esito|data,..." */
    public synchronized String history(String user) {
        StringBuilder sb = new StringBuilder();
        int count = 0;
        for (int i = games.size() - 1; i >= 0 && count < HISTORY_LIMIT; i--) {
            GameRecord record = games.get(i);
            boolean isX = record.playerX().equalsIgnoreCase(user);
            boolean isO = record.playerO().equalsIgnoreCase(user);
            if (!isX && !isO) {
                continue;
            }
            String opponent = isX ? record.playerO() : record.playerX();
            String mySymbol = isX ? "X" : "O";
            String outcome;
            if (record.result().equals("DRAW")) {
                outcome = "PAREGGIO";
            } else if (record.result().equals(mySymbol)) {
                outcome = "VITTORIA";
            } else {
                outcome = "SCONFITTA";
            }

            if (count > 0) {
                sb.append('|');
            }
            sb.append(String.join(",", record.time(), opponent, mySymbol, outcome));
            count++;
        }
        return sb.toString();
    }

    private static String hash(String salt, String pass) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((salt + pass).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
