package tris.server;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.file.Path;
import java.util.Collections;

import tris.common.Protocol;

/** Avvio del server: java tris.server.ServerMain [portaTcp] [portaUdp] */
public class ServerMain {
    public static void main(String[] args) throws Exception {
        int tcpPort = args.length > 0 ? Integer.parseInt(args[0]) : Protocol.DEFAULT_TCP_PORT;
        int udpPort = args.length > 1 ? Integer.parseInt(args[1]) : Protocol.DEFAULT_UDP_PORT;

        UserStore store = new UserStore(Path.of("data"));
        GameManager gameManager = new GameManager(store, udpPort);

        new TcpServer(tcpPort, gameManager, store).start();
        new UdpServer(udpPort, gameManager).start();

        Log.info("SERVER", "Pronto. TCP " + tcpPort + " (registrazione/login), UDP " + udpPort + " (partite)");
        Log.info("SERVER", "Dati salvati nella cartella ./data");
        for (NetworkInterface netInterface : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!netInterface.isUp() || netInterface.isLoopback()) {
                continue;
            }
            for (InetAddress address : Collections.list(netInterface.getInetAddresses())) {
                if (address instanceof Inet4Address) {
                    Log.info("SERVER", "Indirizzo per i client: " + address.getHostAddress());
                }
            }
        }
    }
}
