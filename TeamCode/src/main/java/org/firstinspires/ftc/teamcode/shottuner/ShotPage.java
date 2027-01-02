package org.firstinspires.ftc.teamcode.shottuner;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * A small web page on the robot: http://192.168.43.1:24690 on the robot's Wi-Fi.
 *
 * Made not to get in the way: plain Java, no libraries, its own port, and it exists only while the tuning program runs.
 * Taken by others on a robot: 5555 ADB; 5800-5819 Limelight and its Panels proxy; 8000 FTC Dashboard; 8001, 8002 Panels;
 * 8080, 8081 the Robot Controller app (also serves /dash and /as); 10158, 12649 Pedro AutoTune; 20884 UDP Driver Station.
 * Free ports that Android hands out by itself start at 32768. If our port is taken it tries the next ones, and if
 * nothing works the program goes on without the page.
 * The page can spin the flywheel, shoot and drive only if the program allows it: see fromPage(). Then the robot listens to
 * the phone that pressed last, and stops when that phone is gone.
 */
final class ShotPage {
    static final int PORT = 24690, TRIES = 5;
    private static final List<String> COMMANDS = Arrays.asList("hit", "short", "long", "undo", "next", "save", "closer", "farther", "team", "side", "auto", "full", "trim", "last", "none", "two");
    private static final List<String> POWER = Arrays.asList("go", "flyon", "flyoff", "shoot", "spin", "yes", "no", "split", "feedtest", "recheck");

    private final Queue<String> commands = new ArrayBlockingQueue<>(16);
    private static final int MS_PER_REQUEST = 2000;
    /** Only an address made of numbers, or localhost: a web site that points its own name at the robot is refused. */
    private static final String OUR_HOST = "(localhost|[0-9.]+|\\[[0-9a-fA-F:.]+\\])(:[0-9]+)?";
    private final Set<Socket> clients = ConcurrentHashMap.newKeySet();
    private volatile String state = "{}";
    private volatile long asked = System.nanoTime() - 3_600_000_000_000L;
    private volatile String boss = "";      // the phone that pressed last
    private volatile long bossSeen, heldUntil, released;
    private volatile boolean stop;
    private boolean power;
    private ServerSocket server;
    private ExecutorService workers;

    /** The page may spin, shoot and drive. Call it before open(). */
    void allowPower() { power = true; }

    /** Never throws. Waits a moment for the usual port: ShotLauncher is just closing its page there. */
    void open() {
        for (int i = 0; i < 8 && server == null; i++) {
            open(1);
            if (server == null) try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
        if (server == null) open(TRIES);
    }

    void open(int ports) {
        for (int p = PORT; p < PORT + ports && server == null; p++) {
            try {
                server = new ServerSocket(p, 8);
            } catch (IOException | RuntimeException e) {
                server = null;      // taken, try the next one
            }
        }
        if (server == null) return;
        // 4 threads and a short queue: many open tabs cannot eat the robot's memory
        workers = new ThreadPoolExecutor(4, 4, 1, TimeUnit.SECONDS, new ArrayBlockingQueue<Runnable>(8), r -> thread(r, "shot-tuner-page"));
        final ServerSocket s = server;
        thread(() -> {
            while (!s.isClosed()) {
                Socket c = null;
                try {
                    c = s.accept();
                    final Socket k = c;
                    clients.add(k);
                    workers.execute(() -> serve(k));
                } catch (Throwable e) {     // too busy, closed or out of memory; an error that gets out would stop the whole app
                    shut(c);
                    if (c == null) try { Thread.sleep(50); } catch (InterruptedException ignored) { }
                }
            }
        }, "shot-tuner-accept").start();
    }

    /** 0 = no page. */
    int port() { return server == null ? 0 : server.getLocalPort(); }
    void show(String json) { state = json; }
    /** Is anybody looking? If not, the robot need not prepare the page's data. */
    boolean watched() { return server != null && System.nanoTime() - asked < 3_000_000_000L; }
    /** The next button pressed on the page, or null. */
    String command() { return commands.poll(); }

    /** STOP was pressed on the page. */
    boolean stopped() { return stop; }
    /** Is the phone that pressed last still there? */
    boolean present() { return System.nanoTime() - bossSeen < 1_500_000_000L; }
    /** The button "drive" is held right now. */
    boolean holding() { return System.nanoTime() - heldUntil < 0; }

    static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            if (c == '"' || c == '\\') b.append('\\').append(c);
            else if (c < ' ' || c == '<') b.append(String.format("\\u%04x", (int) c));
            else b.append(c);
        }
        return b.append('"').toString();
    }

    void close() {
        if (server == null) return;
        try { server.close(); } catch (IOException ignored) { }
        workers.shutdownNow();
        for (Socket c : clients) shut(c);       // also ends a thread that waits for a slow phone
    }

    private void serve(Socket c) {
        try {
            if (server.isClosed()) return;
            c.setSoTimeout(1000);
            long end = System.nanoTime() + MS_PER_REQUEST * 1_000_000L;
            BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.US_ASCII), 1024);
            String line = line(in, end);
            if (line == null) return;
            String[] q = line.split(" ");
            boolean ours = false, host = false;
            String who = "";
            long sent = -1;         // the robot's own time that the phone saw last; a press that got stuck on the way is old
            String h;
            for (int i = 0; i < 60 && (h = line(in, end)) != null && !h.isEmpty(); i++) {
                if (h.regionMatches(true, 0, "X-Shot-Tuner:", 0, 13)) {
                    ours = true;
                    String[] w = h.substring(13).trim().split("/");
                    who = w[0];
                    if (w.length > 1) try { sent = Long.parseLong(w[1]); } catch (NumberFormatException ignored) { }
                }   // other web sites cannot send this header
                if (h.regionMatches(true, 0, "Host:", 0, 5)) host = h.substring(5).trim().matches(OUR_HOST);
            }
            String path = q.length > 1 ? q[1] : "";
            if (!host) send(c, "403 Forbidden", "text/plain", "open the page by its number address");
            else if (q[0].equals("GET") && path.equals("/")) send(c, "200 OK", "text/html", ShotPageHtml.TEXT);
            else if (q[0].equals("GET") && path.startsWith("/state")) {
                asked = System.nanoTime();
                if (!boss.isEmpty() && path.equals("/state/" + boss)) bossSeen = asked;
                send(c, "200 OK", "application/json", state);
            } else if (power && q[0].equals("POST") && path.equals("/do/stop")) {
                if (ours) stop = true;
                send(c, ours ? "200 OK" : "403 Forbidden", "text/plain", ours ? "ok" : "no");
            } else if (power && q[0].equals("POST") && (path.equals("/do/hold") || path.equals("/do/release"))) {
                if (ours) {
                    boss(who);
                    if (path.equals("/do/release")) { released = now(); heldUntil = System.nanoTime(); }
                    else if (sent > released && now() - sent < 700) heldUntil = System.nanoTime() + 400_000_000L;
                }
                send(c, ours ? "200 OK" : "403 Forbidden", "text/plain", ours ? "ok" : "no");
            } else if (power && q[0].equals("POST") && path.startsWith("/do/") && POWER.contains(path.substring(4))) {
                boolean fresh = ours && (now() - sent < 1000 && sent >= 0 || path.equals("/do/flyoff"));
                if (fresh) boss(who);
                boolean ok = fresh && commands.offer(path.substring(4));
                send(c, ok ? "200 OK" : "403 Forbidden", "text/plain", ok ? "ok" : "no");
            } else if (q[0].equals("POST") && path.matches("/do/open/\\d{1,2}")) {
                boolean ok = ours && commands.offer("open " + path.substring(9));
                send(c, ok ? "200 OK" : "403 Forbidden", "text/plain", ok ? "ok" : "no");
            } else if (q[0].equals("POST") && path.matches("/do/set/[a-z0-9]{1,8}/.*")) {       // one field of the form
                int k = path.indexOf('/', 8);
                boolean ok = ours && commands.offer("set " + path.substring(8, k) + " " + URLDecoder.decode(path.substring(k + 1), "UTF-8"));
                send(c, ok ? "200 OK" : "403 Forbidden", "text/plain", ok ? "ok" : "no");
            } else if (q[0].equals("POST") && path.startsWith("/do/") && COMMANDS.contains(path.substring(4))) {
                boolean ok = ours && commands.offer(path.substring(4));
                send(c, ok ? "200 OK" : "403 Forbidden", "text/plain", ok ? "ok" : "no");
            } else if (q[0].equals("POST") && path.matches("/do/at/\\d{1,3}(\\.\\d{1,2})?/\\d{1,3}(\\.\\d{1,2})?")) {    // a place on the map
                boolean ok = ours && commands.offer(path.substring(4).replace('/', ' '));
                send(c, ok ? "200 OK" : "403 Forbidden", "text/plain", ok ? "ok" : "no");
            } else send(c, "404 Not Found", "text/plain", "not found");
        } catch (Throwable ignored) {
            // a broken connection is the browser's problem, never the robot's
        } finally {
            shut(c);
        }
    }

    private static long now() { return System.nanoTime() / 1_000_000 & Long.MAX_VALUE; }

    private void boss(String who) {
        boss = who;
        bossSeen = System.nanoTime();
    }

    private static String line(BufferedReader in, long end) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0) return s.length() == 0 ? null : s.toString();
            if (s.length() > 4000 || System.nanoTime() > end) throw new IOException("too long");
            if (c < ' ' && c != '\r' && c != '\t') throw new IOException("not http");     // a browser trying https first
            if (c != '\r') s.append((char) c);
        }
        return s.toString();
    }

    private static void send(Socket c, String status, String type, String body) throws IOException {
        byte[] b = body.getBytes(StandardCharsets.UTF_8);
        OutputStream o = c.getOutputStream();
        o.write(("HTTP/1.1 " + status + "\r\nContent-Type: " + type + "; charset=utf-8\r\nContent-Length: " + b.length
                + "\r\nCache-Control: no-store\r\nX-Frame-Options: DENY\r\nX-Time: " + now() + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
        o.write(b);
        o.flush();
    }

    private static Thread thread(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);     // the robot's own loop goes first
        return t;
    }

    private void shut(Socket c) {
        if (c == null) return;
        clients.remove(c);
        try { c.close(); } catch (IOException ignored) { }
    }
}
