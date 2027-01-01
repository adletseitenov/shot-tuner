import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.io.*;
import java.net.*;
import java.util.Scanner;

/** Real requests to the web page while a pretend robot runs the program. */
public class PageTest extends ShotTunerOpMode {
    double now;
    protected void setup(HardwareMap h) { if (crash) throw new RuntimeException("no motor"); }
    protected ShotTable startTable() { return new ShotTable(new double[]{60, 200}, new double[]{2400, 3200}); }
    protected void setRpm(double r) { now += (r - now) * .2; }
    protected double rpm() { return now; }
    protected void feed(boolean on) { }
    static boolean crash = false;
    static int port = 0, checks = 0;

    static String ask(String method, String path, String headers) throws IOException {
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(3000);
            s.getOutputStream().write((method + " " + path + " HTTP/1.1\r\n" + headers + "\r\n").getBytes("US-ASCII"));
            Scanner c = new Scanner(s.getInputStream(), "UTF-8").useDelimiter("\\A");
            return c.hasNext() ? c.next() : "";
        }
    }
    static final String ME = "Host: 192.168.43.1:24690\r\n", OK = ME + "X-Shot-Tuner: 1\r\n";
    static void ok(boolean b, String what) { checks++; if (!b) throw new AssertionError(what); }
    static void press(String b) throws Exception { ok(ask("POST", "/do/" + b, OK).contains("200 OK"), b); Thread.sleep(250); }
    static String state() throws Exception { ask("GET", "/state", ME); Thread.sleep(250); return ask("GET", "/state", ME); }
    static double at() throws Exception { return Double.parseDouble(state().replaceAll("(?s).*\"distance\":([0-9.]+).*", "$1")); }
    static void wait(PageTest r, String text) throws Exception { for (int i = 0; i < 200 && !r.telemetry.shown.contains(text); i++) Thread.sleep(20); ok(r.telemetry.shown.contains(text), "no " + text); }

    public static void main(String[] a) throws Exception {
        final PageTest r = new PageTest();
        final long t0 = System.nanoTime();
        LinearOpMode.tick = () -> { try { Thread.sleep(5); } catch (InterruptedException e) { LinearOpMode.stopped = true; } ElapsedTime.now = (System.nanoTime() - t0) / 1e9; };
        Thread robot = new Thread(r::runOpMode); robot.start();
        try {
            wait(r, "Page: http");
            port = Integer.parseInt(r.telemetry.shown.replaceAll("(?s).*192.168.43.1:(\\d+).*", "$1"));
            ok(ask("GET", "/", ME).contains("<title>Shot Tuner"), "the page");
            ok(ask("GET", "/state", ME).contains("\"init\":true"), "page knows it is INIT");
            press("next");
            LinearOpMode.started = true; wait(r, "Place");
            ok(state().contains("\"place\":1,"), "a button pressed before START does nothing");
            ok(ask("POST", "/do/next", ME).contains("403"), "another web site cannot press buttons");
            ok(ask("POST", "/do/next", "Host: evil.example\r\nX-Shot-Tuner: 1\r\n").contains("403"), "nor through a false name");
            ok(ask("POST", "/do/spin", OK).contains("404"), "no other commands");
            press("hit"); ok(state().contains("\"note\":\"shoot\""), "no answer without a shot");
            press("team"); ok(state().contains("\"red\":false"), "blue HIVE"); press("team");
            press("at/58/30.5"); ok(state().contains("\"picked\":true") && state().contains("\"far\":false") && Math.abs(at() - 30.25 * 2.54) < .2, "a place picked on the map");
            press("auto"); ok(state().contains("\"picked\":false"), "back to the suggested place"); press("side");
            ok(ask("POST", "/do/at/1e9/5", OK).contains("404") && ask("POST", "/do/at/-5/5", OK).contains("404") && ask("POST", "/do/at/5", OK).contains("404"), "only numbers");
            double d = at(); press("farther"); ok(Math.abs(at() - d - 5) < .01, "distance");
            r.gamepad1.left_bumper = true; Thread.sleep(50); r.gamepad1.left_bumper = false; wait(r, "rpm  READY");
            r.gamepad1.right_trigger = 1; Thread.sleep(50); r.gamepad1.right_trigger = 0; Thread.sleep(50);
            press("short"); ok(state().contains("\"shots\":1,"), "answer from the page");
            press("short"); ok(state().contains("\"shots\":1,"), "only one answer for one shot");
            press("save"); ok(state().contains("\"note\":\"saved\"") && ShotTunerOpMode.saved("shooter", null) != null, "save");
            press("undo"); ok(state().contains("\"shots\":0,"), "undo");
        } finally { LinearOpMode.stopped = true; robot.join(3000); }
        new ServerSocket(port).close(); checks++;       // the port is free after STOP
        crash = true; LinearOpMode.started = LinearOpMode.stopped = false;
        try { new PageTest().runOpMode(); ok(false, "crash"); } catch (RuntimeException e) { checks++; }
        new ServerSocket(port).close();                 // and after a crash
        System.out.println("ok, " + checks + " page checks");
    }
}
