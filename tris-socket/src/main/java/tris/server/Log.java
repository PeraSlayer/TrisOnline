package tris.server;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

final class Log {
    private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("HH:mm:ss");

    private Log() {}

    static void info(String tag, String msg) {
        System.out.println(LocalTime.now().format(FMT) + " [" + tag + "] " + msg);
    }
}
