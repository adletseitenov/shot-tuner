import com.qualcomm.robotcore.eventloop.opmode.*;
import com.qualcomm.robotcore.robot.RobotState;
import org.firstinspires.ftc.robotcore.internal.network.NetworkConnectionHandler;
import java.io.*;
import java.net.*;
import java.util.Scanner;

/** The whole way with no code: start from the page, the form, the motor check, shooting, a lost phone and STOP. */
public class EasyTest extends Stand {
    static int checks = 0;
    static void ok(boolean b, String what) { checks++; if (!b) throw new AssertionError(what + "\n" + last); }
    static String last = "";
    static long time = 0;       // the robot's time, as the page knows it
    static String ask(String method, String path, String who) throws IOException {
        try (Socket s = new Socket("127.0.0.1", 24690)) {
            s.setSoTimeout(3000);
            s.getOutputStream().write((method + " " + path + " HTTP/1.1\r\nHost: 192.168.43.1:24690\r\n" + (who.isEmpty() ? "" : "X-Shot-Tuner: " + who + (who.equals("me") ? "/" + time : "") + "\r\n") + "\r\n").getBytes("US-ASCII"));
            Scanner c = new Scanner(s.getInputStream(), "UTF-8").useDelimiter("\\A");
            return c.hasNext() ? c.next() : "";
        } catch (ConnectException e) { return ""; }
    }
    static String state() throws IOException { last = ask("GET", "/state/me", ""); if (last.contains("X-Time: ")) time = Long.parseLong(last.split("X-Time: ")[1].split("\r")[0]); return last; }
    static boolean press(String b) throws Exception { if (!b.equals("release")) state(); return late(b); }
    static boolean late(String b) throws Exception { return ask("POST", "/do/" + b, "me").contains("200 OK"); }
    static void until(String text, double seconds) throws Exception {
        long end = System.nanoTime() + (long) (seconds * 1e9);
        while (!state().contains(text) && System.nanoTime() < end) Thread.sleep(40);
        ok(last.contains(text), "no " + text);
    }
    static void set(String k, String v) throws Exception { ok(press("set/" + k + "/" + URLEncoder.encode(v, "UTF-8").replace("+", "%20")), k); }
    static void quiet(double seconds) throws Exception { Thread.sleep((long) (seconds * 1000)); }     // the phone is silent
    static String program() { return OpModeManagerImpl.ONE.getActiveOpModeName(); }
    static boolean free() { try { new ServerSocket(24690).close(); return true; } catch (IOException e) { return false; } }

    public static void main(String[] a) throws Exception {
        if (!free()) { System.out.println("SKIPPED: port 24690 is taken on this PC"); return; }
        build(true);
        OpModeManagerImpl.state = RobotState.EMERGENCY_STOP;
        until("\"ds\":false", 3); press("open/0"); quiet(.4); ok(program().startsWith("$"), "no Driver Station: nothing starts");
        OpModeManagerImpl.state = RobotState.RUNNING;
        NetworkConnectionHandler.peer = false; until("\"ds\":false", 3); press("open/0"); quiet(.4); ok(program().startsWith("$"), "robot on, Driver Station off: nothing starts");
        NetworkConnectionHandler.peer = true;
        until("\"ds\":true,\"tuners\":[\"Shot Tuner\"]", 3);
        ok(!press("shoot") && !press("flyon") && !press("stop"), "nothing moves before a program runs");
        ok(!ask("POST", "/do/open/0", "").contains("200 OK"), "another web site cannot start the robot");
        // a match program closes the page
        OpModeManagerImpl.ONE.initOpMode("Match"); quiet(.6); ok(free(), "no page while another program runs");
        OpModeManagerImpl.ONE.initOpMode("$Stop$Robot$"); until("\"off\":true", 3);

        ok(press("open/0"), "open"); until("\"form\"", 4);
        ok(last.contains("\"missing\":\"m1\"") && last.contains("\"shooterLeft\"") && last.contains("\"servos\":[\"kicker\"]"), "names from the robot configuration");
        press("go"); quiet(.3); ok(!LinearOpMode.started, "an empty form cannot be started");
        set("m1", "shooterLeft"); until("\"missing\":\"fd\"", 2); set("fd", "kicker"); until("\"missing\":\"\"", 2);
        set("m2", "shooterLeft"); until("\"missing\":\"m2\"", 2); set("m2", "shooterRight"); until("\"missing\":\"\"", 2);
        set("table", "85 \u00ab<b>\""); until("\"missing\":\"table\"", 2);
        set("table", "return new ShotTable(new double[]{85, 150}, new double[]{2381, 2423});  // cm, rpm"); until("\"missing\":\"\"", 2);
        set("ticks", "abc"); until("\"missing\":\"ticks\"", 2); set("ticks", "28"); until("\"missing\":\"\"", 2);
        ok(wheel == 0 && most == 0, "nothing turned in INIT");
        press("go"); until("\"check\":\"ask\"", 2); ok(most == 0, "nothing turns until it is asked to");

        // the check: the left motor is mounted the other way round, so the wheel first turns inwards, and the two motors fight
        press("spin"); quiet(.5); ok(wheel < -50, "turns slowly " + wheel);
        quiet(1.6); ok(state().contains("\"ask\""), "phone gone: the test stops");
        press("spin"); until("\"turns\"", 14); ok(last.contains("\"swapped\":true") && most < 2500, "the second motor was turned round, top " + most);
        press("no"); until("\"ask\"", 2); press("spin"); until("\"check\":\"turns\"", 14); ok(!last.contains("\"swapped\":true"), "still one way");
        press("yes"); until("\"check\":\"feed\"", 2); press("feedtest"); until("\"fed\"", 2); ok(balls == 1 && arm == 0, "pushed once and came back");
        press("yes"); until("\"back\"", 2); ok(places == 0, "not yet"); press("yes"); until("\"place\":1", 2); ok(places == 1, "starting pose set again"); ok(last.contains("\"on\":false"), "the flywheel waits for a button");

        press("shoot"); quiet(.3); ok(balls == 1, "no shot with the flywheel off");
        // driving: only while the button is held
        double[] was = at; for (int i = 0; i < 5; i++) { press("hold"); Thread.sleep(100); } ok(was != at && to != null, "drives while held");
        press("release"); quiet(.1); ok(to == null, "stops when let go");
        press("hold"); quiet(.7); ok(to == null, "stops when the phone is silent");
        state(); press("release"); late("hold"); quiet(.1); ok(to == null, "a press that was stuck on the way and came after letting go does nothing");
        state(); quiet(1.1); ok(!late("flyon") && !late("shoot"), "an old press does nothing"); ok(state().contains("\"on\":false"), "still off");
        at = new double[]{9, 103.3, 0};        // carried to another place: the first press must shoot all the same
        press("flyon"); until("\"ready\":true", 8); ok(wheel > 2000, "throws outwards " + wheel);
        press("shoot"); until("\"fired\":2", 2); ok(balls == 2, "one ball " + balls); until("\"feeding\":false", 2); ok(arm == 0, "the servo is back");
        press("hit"); until("\"shots\":1", 2);
        quiet(1.9); ok(state().contains("\"on\":false") && last.contains("nophone"), "phone gone: the flywheel stops");
        press("flyon"); until("\"ready\":true", 8); ask("GET", "/state/other", ""); quiet(1.7); ask("GET", "/state/other", "");
        ok(state().contains("\"on\":false"), "somebody else who only looks does not keep it running");
        press("flyon"); until("\"ready\":true", 8); press("shoot"); until("\"fired\":2", 2); until("\"feeding\":false", 2); press("hit"); until("\"shots\":2", 2);
        press("next"); until("\"place\":2", 2); ok(last.contains("\"on\":false"), "next place: the flywheel stops, people come near");
        press("flyon"); quiet(.3); long t = System.nanoTime(); ok(press("stop"), "stop"); while (!program().startsWith("$") && System.nanoTime() - t < 2e9) Thread.sleep(5);
        ok(program().startsWith("$") && System.nanoTime() - t < 5e8 && to == null, "STOP ends the program at once"); ok(left.velocity == 0 && left.power == 0 && right.velocity == 0 && right.power == 0, "motors off");
        until("\"off\":true", 3);

        // the Driver Station pressed START before the form was ready
        press("open/0"); until("\"form\"", 4); set("fd", ""); until("\"missing\":\"fd\"", 2); LinearOpMode.started = true; quiet(.2); arm = .33; set("fd", "kicker"); until("\"missing\":\"\"", 2); quiet(.3);
        ok(arm == .33 && last.contains("\"form\""), "the servo waits for Start on the page"); press("go"); until("\"ask\"", 2); press("stop"); until("\"off\":true", 3);
        press("open/0"); until("\"form\"", 4); set("fd", ""); until("\"missing\":\"fd\"", 2); OpModeManagerImpl.ONE.initOpMode("$Stop$Robot$"); until("\"off\":true", 3); ok(OpModeManagerImpl.crash == null, "STOP with an empty form");
        press("open/0"); until("\"form\"", 4); set("fd", "kicker"); until("\"missing\":\"\"", 2); press("go"); until("\"ask\"", 2); press("spin"); until("\"turns\"", 14); press("yes"); until("\"feed\"", 2); press("feedtest"); until("\"fed\"", 2); press("yes"); until("\"back\"", 2); press("yes"); until("\"place\":1", 2); press("stop"); until("\"off\":true", 3);
        // the second time the form is filled in and the check is not needed
        press("open/0"); until("\"form\"", 4); ok(last.contains("\"missing\":\"\"") && last.contains("\"checked\":true"), "the robot remembers");
        press("go"); until("\"place\":1", 2); press("stop"); until("\"off\":true", 3);
        // faults
        left.noEncoder = true; press("open/0"); until("\"form\"", 4); press("recheck"); until("\"checked\":false", 2); press("go"); until("\"ask\"", 2); press("spin"); until("\"noencoder\"", 6);
        left.noEncoder = false; left.wires = true; most = 0; until("\"rpm\":0", 9); press("spin"); until("\"backwards\"", 6); ok(most < 2500, "no run-away with a wrong encoder"); left.wires = false;
        right.noEncoder = true; quiet(.2); press("spin"); until("\"noencoder2\"", 14); right.noEncoder = false;
        press("stop"); until("\"off\":true", 3);
        // the Driver Station's STOP works too
        press("open/0"); until("\"form\"", 4); OpModeManagerImpl.ONE.initOpMode("$Stop$Robot$"); until("\"off\":true", 3);
        ok(OpModeManagerImpl.crash == null, "no crash");
        System.out.println("ok, " + checks + " checks with no code");
        System.exit(0);
    }
}
