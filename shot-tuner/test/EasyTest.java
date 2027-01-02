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
        set("m1", "shooterLeft"); until("\"missing\":\"wk\"", 2); set("n", "2"); until("\"missing\":\"m2\"", 2); set("m2", "shooterLeft"); quiet(.3); until("\"missing\":\"m2\"", 2); set("n", "1"); until("\"missing\":\"wk\"", 2); ok(last.contains("\"m2\":\"\""), "one motor: the second is forgotten"); set("wk", "goBILDA Hogback|96"); until("\"missing\":\"f1\"", 2); ok(last.contains("\"wheel\":\"96\""), "a wheel from the list"); set("grip", "10"); until("\"missing\":\"grip\"", 2); set("grip", "95"); set("wk", "?"); until("\"missing\":\"wheel\"", 2); set("wheel", "48"); until("\"missing\":\"f1\"", 2); ok(true, "");
        set("f1", "kicker"); until("\"missing\":\"a1\"", 2); set("a1", "0"); set("b1", "0"); until("\"missing\":\"b1\"", 2); set("b1", "0,5"); until("\"missing\":\"\"", 2);
        ok(last.contains("\"len\":\"457\"") && last.contains("\"size\":[17.99"), "an 18 inch robot at first");
        set("len", "4500"); until("\"missing\":\"len\"", 2); set("len", "450"); set("wid", "376"); set("sf", "-300"); until("\"missing\":\"sf\"", 2); set("sf", "-50"); set("sl", "12,7"); set("sh", "180"); until("\"shooter\":180", 2);
        ok(last.contains("\"missing\":\"\"") && last.replaceAll("(?s).*\"size\":\\[([0-9.]+),([0-9.]+)\\],\"at\":\\[([-0-9.]+),([0-9.]+).*", "$1 $2 $3 $4").matches("17\\.7\\d* 14\\.8\\d* -1\\.9\\d* 0?\\.5\\d*"), "size and shooter go to the map: " + last.replaceAll("(?s).*(\"size\".{60}).*", "$1"));
        set("len", "457"); set("wid", "457"); set("sf", "0"); set("sl", "0"); set("sh", "0");
        set("gear", "1"); until("\"missing\":\"zm\"", 2); set("zm", "20"); set("zw", "40"); until("\"missing\":\"\"", 2); set("gear", "0");
        set("f2", "shooterLeft"); until("\"missing\":\"f2\"", 2); set("f2", "kicker"); until("\"missing\":\"f2\"", 2); set("f2", "intake"); until("\"missing\":\"\"", 2);
        press("go"); until("\"ask\"", 2); OpModeManagerImpl.ONE.initOpMode("$Stop$Robot$"); until("\"off\":true", 3); press("open/0"); until("\"form\"", 4);
        set("m2", "shooterLeft"); until("\"missing\":\"m2\"", 2); set("m2", "shooterRight"); until("\"missing\":\"\"", 2);
        set("table", "85 \u00ab<b>\""); until("\"missing\":\"table\"", 2);
        set("table", "return new ShotTable(new double[]{85, 150}, new double[]{2381, 2423});  // cm, rpm"); until("\"missing\":\"\"", 2);
        set("ticks", "abc"); until("\"missing\":\"ticks\"", 2); set("ticks", "28"); until("\"missing\":\"\"", 2);
        ok(wheel == 0 && most == 0, "nothing turned in INIT");
        press("go"); until("\"check\":\"ask\"", 2); ok(most == 0, "nothing turns until it is asked to");

        // the check: both at once, against each other at first; then the wheel turns inwards
        right.mount = -1;
        press("spin"); quiet(.5); ok(Math.abs(wheel) < 60, "opposite ways on the same side: they hold each other " + wheel);
        until("\"turns\"", 9); ok(last.contains("\"swapped\":true") && last.contains("\"two\":true") && most < 2500, "fixed by itself, top " + most);
        ok(left.dir == right.dir, "both the same way now");
        press("recheck"); press("spin"); quiet(.6); quiet(1.8); ok(state().contains("\"ask\""), "phone gone: the test stops"); ok(left.power == 0 && right.power == 0, "motors off");
        press("spin"); until("\"turns\"", 14); boolean out = wheel > 0;
        press("split"); until("\"ask\"", 2); ok(left.dir != right.dir, "only the second one turned round"); press("spin"); until("\"turns\"", 14); ok(last.contains("\"swapped\":true") && left.dir == right.dir, "and back, as they hold each other");
        if (!out) { press("no"); until("\"ask\"", 2); press("spin"); until("\"turns\"", 14); ok(!last.contains("\"swapped\":true"), "still together"); }
        ok(wheel > 0, "throws out " + wheel);
        press("yes"); until("\"check\":\"feed\"", 2); ok(last.contains("\"part\":\"kicker\"") && last.contains("\"servo\":true"), "first the servo"); press("feedtest"); quiet(.2); ok(intake.power == 0, "one part at a time"); until("\"fed\"", 2); ok(balls == 1 && arm == 0, "opened once and came back");
        press("yes"); until("\"part\":\"intake\"", 2); press("feedtest"); quiet(.2); ok(intake.power == 1 && arm == 0, "then the intake"); until("\"fed\"", 2); ok(intake.power == 0, "off again");
        press("no"); until("\"feed\"", 2); press("feedtest"); quiet(.2); ok(intake.power == -1, "the other way"); until("\"fed\"", 2);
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
        press("shoot"); until("\"fired\":2", 2); ok(balls == 2, "one ball " + balls); until("\"feeding\":false", 2); ok(arm == 0 && intake.power == 0, "everything is back");
        ok(last.contains("\"feed\":0.55"), "0.4 s and 0.15 s for the gate"); press("none"); until("\"fired\":0", 2); ok(last.contains("\"feed\":0.65") && last.contains("\"shots\":0"), "no ball: feeds longer, no answer");
        press("shoot"); quiet(.08); ok(arm > .4 && intake.power == 0, "the gate first"); quiet(.3); ok(intake.power == -1, "then the intake"); until("\"fired\":2", 2); until("\"feeding\":false", 2); until("\"dip\":0.", 4); double dip = Double.parseDouble(last.replaceAll("(?s).*\"dip\":([0-9.]+).*", "$1")); ok(dip > .06 && dip < .2 && !last.contains("\"back\":-1"), "slowed down by " + dip);
        press("two"); until("\"feed\":0.55", 2); ok(!last.contains("\"fired\":0"), "two balls: still asks where the first one went");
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
        press("open/0"); until("\"form\"", 4); set("f1", ""); set("f2", ""); until("\"missing\":\"f1\"", 2); LinearOpMode.started = true; quiet(.2); arm = .33; set("f1", "kicker"); set("a1", "0"); set("b1", "0.5"); until("\"missing\":\"\"", 2); quiet(.3);
        ok(arm == .33 && last.contains("\"form\""), "the servo waits for Start on the page"); press("go"); until("\"ask\"", 2); press("stop"); until("\"off\":true", 3);
        press("open/0"); until("\"form\"", 4); set("f1", ""); set("f2", ""); until("\"missing\":\"f1\"", 2); OpModeManagerImpl.ONE.initOpMode("$Stop$Robot$"); until("\"off\":true", 3); ok(OpModeManagerImpl.crash == null, "STOP with an empty form");
        press("open/0"); until("\"form\"", 4); set("f1", "kicker"); set("a1", "0"); set("b1", "0.5"); until("\"missing\":\"\"", 2); press("go"); until("\"ask\"", 2); press("spin"); until("\"turns\"", 14); press("yes"); until("\"feed\"", 2); press("feedtest"); until("\"fed\"", 2); press("yes"); until("\"back\"", 2); press("yes"); until("\"place\":1", 2); press("stop"); until("\"off\":true", 3);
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
