package tris.server;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;

import tris.common.Protocol;

/**
 * Server UDP: gestisce le partite in corso.
 *  HELLO;gameId;token            -> entra in partita / segno di vita / richiesta stato
 *  MOVE;gameId;token;cella;seq   -> mossa (cella 0-8, seq crescente per ogni nuova mossa)
 *  QUIT;gameId;token             -> abbandono
 * Risposte: STATE;... (stato completo) oppure ERR;gameId;messaggio
 */
public class UdpServer {
    private static final long SWEEP_INTERVAL_MS = 2000;

    private final DatagramSocket socket;
    private final GameManager gameManager;

    public UdpServer(int port, GameManager gameManager) throws SocketException {
        this.socket = new DatagramSocket(port);
        this.gameManager = gameManager;
    }

    public void start() {
        Thread receiveThread = new Thread(this::receiveLoop, "udp-server");
        receiveThread.start();

        Thread sweeperThread = new Thread(this::sweepLoop, "udp-sweeper");
        sweeperThread.setDaemon(true);
        sweeperThread.start();
    }

    private void receiveLoop() {
        byte[] buffer = new byte[512];
        while (!socket.isClosed()) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(packet);
                handlePacket(packet);
            } catch (IOException e) {
                if (!socket.isClosed()) {
                    Log.info("UDP", "Errore: " + e.getMessage());
                }
            } catch (RuntimeException e) {
                Log.info("UDP", "Pacchetto scartato: " + e);
            }
        }
    }

    private void handlePacket(DatagramPacket packet) {
        String message = new String(packet.getData(), packet.getOffset(), packet.getLength(), StandardCharsets.UTF_8).trim();
        String[] parts = message.split(Protocol.SEP, -1);
        if (parts.length < 3) {
            return;
        }

        InetSocketAddress senderAddress = new InetSocketAddress(packet.getAddress(), packet.getPort());
        String command = parts[0];
        String gameId = parts[1];
        String token = parts[2];

        Game game = gameManager.game(gameId);
        if (game == null) {
            send("ERR;" + gameId + ";Partita inesistente o terminata", senderAddress);
            return;
        }
        int playerIndex = game.playerIndex(token);
        if (playerIndex < 0) {
            send("ERR;" + gameId + ";Non autorizzato", senderAddress);
            return;
        }

        int versionBefore = game.version();
        game.touch(playerIndex, senderAddress);

        switch (command) {
            case Protocol.HELLO -> {
                if (game.version() != versionBefore) {
                    broadcast(game); // entrambi i giocatori sono collegati: la partita è iniziata
                } else {
                    send(game.state().toMessage(), senderAddress);
                }
            }
            case Protocol.MOVE -> {
                if (parts.length < 5) {
                    return;
                }
                int cell;
                int seq;
                try {
                    cell = Integer.parseInt(parts[3]);
                    seq = Integer.parseInt(parts[4]);
                } catch (NumberFormatException e) {
                    return;
                }
                String error = game.move(playerIndex, cell, seq);
                if (error != null) {
                    send("ERR;" + game.id() + ";" + error, senderAddress);
                    send(game.state().toMessage(), senderAddress);
                } else {
                    broadcast(game);
                }
            }
            case Protocol.QUIT -> {
                game.forfeit(playerIndex, "FORFEIT");
                broadcast(game);
            }
            default -> {
            }
        }
    }

    /** Controlla ogni 2 secondi eventuali giocatori in timeout e rimuove le partite vecchie. */
    private void sweepLoop() {
        while (!socket.isClosed()) {
            try {
                Thread.sleep(SWEEP_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
            try {
                long now = System.currentTimeMillis();
                for (Game game : gameManager.allGames()) {
                    if (game.checkTimeouts(now)) {
                        broadcast(game);
                    }
                    if (game.removable(now)) {
                        gameManager.remove(game.id());
                    }
                }
            } catch (RuntimeException e) {
                Log.info("UDP", "Errore nel controllo timeout: " + e);
            }
        }
    }

    private void broadcast(Game game) {
        String stateMessage = game.state().toMessage();
        for (InetSocketAddress address : game.addresses()) {
            if (address != null) {
                send(stateMessage, address);
            }
        }
    }

    private void send(String message, InetSocketAddress destination) {
        byte[] bytes = message.getBytes(StandardCharsets.UTF_8);
        try {
            socket.send(new DatagramPacket(bytes, bytes.length, destination));
        } catch (IOException e) {
            Log.info("UDP", "Invio fallito verso " + destination + ": " + e.getMessage());
        }
    }
}
