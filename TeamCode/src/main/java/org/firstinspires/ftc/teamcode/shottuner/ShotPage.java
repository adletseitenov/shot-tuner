package org.firstinspires.ftc.teamcode.shottuner;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * A small web page on the robot: http://192.168.43.1:24690 on the robot's Wi-Fi.
 *
 * Made not to get in the way: plain Java, no libraries, its own port, and it exists only while the tuning program runs.
 * FTC Dashboard uses 8080 and 8000, Panels 8001 and 8002. If the port is taken it tries the next ones, and if nothing
 * works the program goes on without the page. The page can only send answers; it cannot spin the flywheel or shoot.
 */
final class ShotPage {
    static final int PORT = 24690, TRIES = 5;
    private static final List<String> COMMANDS = Arrays.asList("hit", "short", "long", "undo", "next", "save", "closer", "farther");

    private final Queue<String> commands = new ArrayBlockingQueue<>(16);
    private volatile String state = "{}";
    private ServerSocket server;
    private ExecutorService workers;

    /** Never throws. */
    void open() {
        for (int p = PORT; p < PORT + TRIES && server == null; p++) {
            try {
                server = new ServerSocket(p, 8);
            } catch (IOException | RuntimeException e) {
                server = null;      // taken, try the next one
            }
        }
        if (server == null) return;
        // 2 threads and a short queue: many open tabs cannot eat the robot's memory
        workers = new ThreadPoolExecutor(2, 2, 1, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(8), r -> thread(r, "shot-tuner-page"));
        final ServerSocket s = server;
        thread(() -> {
            while (!s.isClosed()) {
                Socket c = null;
                try {
                    c = s.accept();
                    final Socket k = c;
                    workers.execute(() -> serve(k));
                } catch (IOException | RejectedExecutionException e) {
                    shut(c);
                }
            }
        }, "shot-tuner-accept").start();
    }

    /** 0 = no page. */
    int port() { return server == null ? 0 : server.getLocalPort(); }
    void show(String json) { state = json; }
    /** The next button pressed on the page, or null. */
    String command() { return commands.poll(); }

    void close() {
        if (server == null) return;
        try { server.close(); } catch (IOException ignored) { }
        workers.shutdownNow();
    }

    private void serve(Socket c) {
        try {
            c.setSoTimeout(1000);
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.US_ASCII), 1024);
            String line = line(in);
            if (line == null) return;
            String[] q = line.split(" ");
            boolean ours = false;
            String h;
            for (int i = 0; i < 60 && (h = line(in)) != null && !h.isEmpty(); i++)
                if (h.toLowerCase().startsWith("x-shot-tuner:")) ours = true;   // other web sites cannot send this header
            String path = q.length > 1 ? q[1] : "";
            if (q[0].equals("GET") && path.equals("/")) send(c, "200 OK", "text/html", ShotPageHtml.TEXT);
            else if (q[0].equals("GET") && path.equals("/state")) send(c, "200 OK", "application/json", state);
            else if (q[0].equals("POST") && path.startsWith("/do/") && COMMANDS.contains(path.substring(4))) {
                boolean ok = ours && commands.offer(path.substring(4));
                send(c, ok ? "200 OK" : "403 Forbidden", "text/plain", ok ? "ok" : "no");
            } else send(c, "404 Not Found", "text/plain", "not found");
        } catch (IOException | RuntimeException ignored) {
            // a broken connection is the browser's problem, never the robot's
        } finally {
            shut(c);
        }
    }

    private static String line(BufferedReader in) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0) return s.length() == 0 ? null : s.toString();
            if (s.length() > 4000) throw new IOException("line too long");
            if (c != '\r') s.append((char) c);
        }
        return s.toString();
    }

    private static void send(Socket c, String status, String type, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        OutputStream o = c.getOutputStream();
        o.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + b.length
                + "\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(b);
        o.flush();
    }

    private static Thread thread(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);     // the robot's own loop goes first
        return t;
    }

    private static void shut(Socket c) {
        if (c != null) try { c.close(); } catch (IOException ignored) { }
    }
}
