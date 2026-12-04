package tris.client;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.function.Consumer;

import tris.common.GameState;
import tris.common.Protocol;

/**
 * Client UDP della partita.
 *  - Ogni 500 ms invia HELLO per entrare in partita, restare attivo e recuperare eventuali STATE persi.
 *  - Ritrasmette l'ultima mossa (MOVE) ogni 500 ms finché il server non risponde con una versione più recente.
 *  - Scarta pacchetti STATE vecchi o duplicati confrontando la versione.
 * Le callback arrivano sul thread di rete: la UI deve usare Platform.runLater.
 */
public class UdpGameClient {
    private static final long HEARTBEAT_INTERVAL_MS = 500;

    private final DatagramSocket socket;
    private final InetSocketAddress serverAddress;
    private final String gameId;
    private final String token;
    private final Consumer<GameState> onState;
    private final Consumer<String> onError;

    private Thread heartbeatThread;
    private volatile boolean closed;

    // Stato condiviso tra thread UI (sendMove) e thread di rete (receiveLoop / heartbeatLoop)
    private int bestVersion = -1;
    private String pendingMove;
    private int pendingVersion;
    private int seq;

    public UdpGameClient(String host, int udpPort, String gameId, String token,
                         Consumer<GameState> onState, Consumer<String> onError) throws IOException {
        this.socket = new DatagramSocket();
        this.serverAddress = new InetSocketAddress(InetAddress.getByName(host), udpPort);
        this.gameId = gameId;
        this.token = token;
        this.onState = onState;
        this.onError = onError;
    }

    public void start() {
        Thread receiveThread = new Thread(this::receiveLoop, "udp-rx");
        receiveThread.setDaemon(true);
        receiveThread.start();

        heartbeatThread = new Thread(this::heartbeatLoop, "udp-heartbeat");
        heartbeatThread.setDaemon(true);
        heartbeatThread.start();
    }

    public void sendMove(int cell) {
        String moveMessage;
        synchronized (this) {
            seq++;
            pendingVersion = bestVersion;
            pendingMove = String.join(Protocol.SEP, Protocol.MOVE, gameId, token,
                    String.valueOf(cell), String.valueOf(seq));
            moveMessage = pendingMove;
        }
        send(moveMessage);
    }

    /** Abbandono: invia il pacchetto 3 volte per ridurre il rischio che vada perso su UDP. */
    public void quit() {
        String msg = String.join(Protocol.SEP, Protocol.QUIT, gameId, token);
        for (int i = 0; i < 3; i++) {
            send(msg);
        }
    }

    public void close() {
        closed = true;
        if (heartbeatThread != null) {
            heartbeatThread.interrupt();
        }
        socket.close();
    }

    private void heartbeatLoop() {
        String helloMessage = String.join(Protocol.SEP, Protocol.HELLO, gameId, token);
        while (!closed) {
            String moveToResend = getPendingMove();
            if (moveToResend != null) {
                send(moveToResend);
            }
            send(helloMessage);

            try {
                Thread.sleep(HEARTBEAT_INTERVAL_MS);
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void receiveLoop() {
        byte[] buffer = new byte[512];
        while (!closed) {
            try {
                DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
                socket.receive(packet);
                String msg = new String(packet.getData(), 0, packet.getLength(), StandardCharsets.UTF_8).trim();

                if (msg.startsWith(Protocol.STATE + Protocol.SEP)) {
                    GameState state = GameState.parse(msg);
                    if (acceptState(state)) {
                        onState.accept(state);
                    }
                } else if (msg.startsWith(Protocol.ERR + Protocol.SEP)) {
                    clearPendingMove();
                    String[] parts = msg.split(Protocol.SEP, 3);
                    onError.accept(parts.length > 2 ? parts[2] : "Errore");
                }
            } catch (IOException e) {
                // Socket chiuso a fine partita o errore temporaneo: il ciclo termina quando closed è true
            } catch (RuntimeException e) {
                // Pacchetto malformato: ignorato
            }
        }
    }

    private synchronized String getPendingMove() {
        return pendingMove;
    }

    private synchronized boolean acceptState(GameState state) {
        if (!state.gameId().equals(gameId) || state.version() <= bestVersion) {
            return false;
        }
        bestVersion = state.version();
        if (pendingMove != null && state.version() > pendingVersion) {
            pendingMove = null;
        }
        return true;
    }

    private synchronized void clearPendingMove() {
        pendingMove = null;
    }

    private void send(String msg) {
        if (closed) {
            return;
        }
        byte[] bytes = msg.getBytes(StandardCharsets.UTF_8);
        try {
            socket.send(new DatagramPacket(bytes, bytes.length, serverAddress));
        } catch (IOException e) {
            // Su UDP un invio fallito viene ritentato al prossimo heartbeat
        }
    }
}
