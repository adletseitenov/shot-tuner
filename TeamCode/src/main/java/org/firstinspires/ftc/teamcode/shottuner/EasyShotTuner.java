package org.firstinspires.ftc.teamcode.shottuner;

import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.Servo;
import com.qualcomm.robotcore.util.ElapsedTime;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shot Tuner without code: open http://192.168.43.1:24690 on the robot's Wi-Fi, choose your motors there and press the
 * buttons. The robot remembers the form. One or two flywheel motors and one thing that feeds: a servo, a continuous
 * servo or a motor. Anything else: see SimpleShotTuner.
 */
@TeleOp(name = "Shot Tuner", group = "tuning")
public class EasyShotTuner extends ShotTunerOpMode {
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");
    private static final List<String> KEYS = Arrays.asList("m1", "r1", "m2", "r2", "ticks", "ratio", "max", "kind", "fd", "rest", "push", "time", "power", "unit", "table");
    /** A change of these needs a new check of the flywheel. */
    private static final List<String> WIRING = Arrays.asList("m1", "r1", "m2", "r2", "ticks", "ratio", "kind", "fd", "rest", "push", "time", "power");

    private final Properties p = new Properties();
    private HardwareMap hw;
    private Set<String> motors = new TreeSet<>(), servos = new TreeSet<>(), crs = new TreeSet<>();
    private DcMotorEx one, two;
    private Servo servo;
    private CRServo cr;
    private DcMotor feeder;
    private ShotTable table;
    private boolean swap;       // the second motor was found to work against the first one

    // ---- the form
    @Override
    protected void setup(HardwareMap hw) {
        this.hw = hw;
        motors = new TreeSet<>(hw.getAllNames(DcMotorEx.class));
        servos = new TreeSet<>(hw.getAllNames(Servo.class));
        crs = new TreeSet<>(hw.getAllNames(CRServo.class));
        String[] first = {"ticks", "28", "ratio", "1", "kind", "servo", "rest", "0", "push", "0.5", "time", "0.4", "power", "1", "unit", "cm",
                "table", "85 2380\n100 2265\n120 2290\n150 2425\n200 2700"};
        for (int i = 0; i < first.length; i += 2) p.setProperty(first[i], first[i + 1]);
        try (InputStream in = new FileInputStream(setupFile())) { p.load(in); } catch (IOException | RuntimeException ignored) { }
        table = parse(p.getProperty("table", ""));
    }

    private static File setupFile() { return new File(file("x").getParentFile(), "setup.properties"); }

    @Override
    boolean fill(String key, String value) {
        if (!KEYS.contains(key) || value.length() > 1500) return false;
        value = value.trim();
        if (value.equals(p.getProperty(key, ""))) return false;
        p.setProperty(key, value);
        if (WIRING.contains(key)) p.remove("checked");
        store();
        if (key.equals("table")) table = parse(value);
        return key.equals("table") || key.equals("unit");
    }

    private void store() {
        File f = setupFile(), t = new File(f.getPath() + ".new");
        f.getParentFile().mkdirs();
        try (FileOutputStream o = new FileOutputStream(t)) {
            p.store(o, "Shot Tuner: what was filled in on the page");
            o.flush();
            o.getFD().sync();
        } catch (IOException e) { return; }     // it still works until the robot is switched off
        t.renameTo(f);
    }

    /** "85 2380" in every line, or the line new ShotTable(...) from the web site. null = not a table. */
    static ShotTable parse(String s) {
        try {
            List<double[]> rows = new ArrayList<>();
            if (s.contains("{")) {
                String[] q = s.split("[{}]");
                List<Double> d = numbers(q[1]), r = numbers(q[3]);
                if (d.size() != r.size()) return null;
                for (int i = 0; i < d.size(); i++) rows.add(new double[]{d.get(i), r.get(i)});
            } else for (String line : s.split("\n")) {
                if (line.trim().isEmpty()) continue;
                List<Double> n = numbers(line);
                if (n.size() != 2) return null;
                rows.add(new double[]{n.get(0), n.get(1)});
            }
            double[] d = new double[rows.size()], r = new double[d.length];
            for (int i = 0; i < d.length; i++) { d[i] = rows.get(i)[0]; r[i] = rows.get(i)[1]; }
            ShotTable t = new ShotTable(d, r);
            return t.min() > 0 ? t : null;
        } catch (RuntimeException e) { return null; }
    }

    private static List<Double> numbers(String s) {
        List<Double> n = new ArrayList<>();
        Matcher m = NUMBER.matcher(s);
        while (m.find()) n.add(Double.parseDouble(m.group()));
        return n;
    }

    private double d(String key) {
        try { return Double.parseDouble(p.getProperty(key, "").replace(',', '.')); } catch (NumberFormatException e) { return Double.NaN; }
    }
    private boolean yes(String key) { return p.getProperty(key, "").equals("1"); }
    private String s(String key) { return p.getProperty(key, ""); }
    private Set<String> feeders() { return s("kind").equals("motor") ? motors : s("kind").equals("cr") ? crs : servos; }

    @Override
    String missing() {
        if (!motors.contains(s("m1"))) return "m1";
        if (!s("m2").isEmpty() && (!motors.contains(s("m2")) || s("m2").equals(s("m1")))) return "m2";
        if (!(d("ticks") >= 1 && d("ticks") <= 100000)) return "ticks";
        if (!(d("ratio") >= .05 && d("ratio") <= 20)) return "ratio";
        if (!s("max").isEmpty() && !(d("max") >= 300 && d("max") <= 30000)) return "max";
        if (!feeders().contains(s("fd")) || s("kind").equals("motor") && (s("fd").equals(s("m1")) || s("fd").equals(s("m2")))) return "fd";
        if (s("kind").equals("servo")) {
            if (!(d("rest") >= 0 && d("rest") <= 1)) return "rest";
            if (!(d("push") >= 0 && d("push") <= 1) || d("push") == d("rest")) return "push";
        } else if (!(Math.abs(d("power")) >= .05 && Math.abs(d("power")) <= 1)) return "power";
        if (!(d("time") >= .05 && d("time") <= 3)) return "time";
        return table == null ? "table" : table.max() > (unit().equals("in") ? 150 : 380) ? "far" : "";      // longer than the field: wrong unit
    }

    @Override
    String form() {
        StringBuilder b = new StringBuilder(",\"form\":{");
        for (String k : KEYS) b.append(ShotPage.quote(k)).append(":").append(ShotPage.quote(s(k))).append(",");
        return b.append("\"missing\":").append(ShotPage.quote(missing())).append(",\"checked\":").append(yes("checked"))
                .append("},\"motors\":").append(list(motors)).append(",\"servos\":").append(list(servos)).append(",\"crs\":").append(list(crs)).toString();
    }

    private static String list(Set<String> names) {
        StringBuilder b = new StringBuilder("[");
        for (String n : names) b.append(b.length() > 1 ? "," : "").append(ShotPage.quote(n));
        return b.append("]").toString();
    }

    // ---- the robot as the form describes it
    @Override
    protected boolean fromPage() { return true; }
    @Override
    protected ShotTable startTable() { return table != null ? table : new ShotTable(new double[]{100}, new double[]{2300}); }
    @Override
    protected String unit() { return s("unit").equals("in") ? "in" : "cm"; }
    @Override
    protected double distanceStep() { return unit().equals("in") ? 2 : 5; }
    /** One file for each unit, so that inches are never read as centimetres. */
    @Override
    protected String tableName() { return unit().equals("in") ? "shooter-in" : "shooter"; }
    @Override
    protected double feedSeconds() { return d("time"); }
    private double ticks() { return d("ticks") * d("ratio"); }
    /** A bare goBILDA or REV motor: 28 ticks, 6000 rpm. Gears change both, so this fits other ratios too. */
    @Override
    protected double maxRpm() { return Math.min(s("max").isEmpty() ? .92 * 6000 * 28 / ticks() : d("max"), 32000 * 60 / ticks()); }

    @Override
    protected void setRpm(double rpm) {
        for (DcMotorEx m : new DcMotorEx[]{one, two}) {
            if (m == null) continue;
            if (rpm > 0) m.setVelocity(rpm * ticks() / 60); else m.setPower(0);
        }
    }

    @Override
    protected double rpm() { return speed(one); }
    private double speed(DcMotorEx m) { return m.getVelocity() * 60 / ticks(); }

    @Override
    protected void feed(boolean on) {
        if (servo != null) servo.setPosition(d(on ? "push" : "rest"));
        if (cr != null) cr.setPower(on ? d("power") : 0);
        if (feeder != null) feeder.setPower(on ? d("power") : 0);
    }

    private void connect() {
        one = hw.get(DcMotorEx.class, s("m1"));
        two = s("m2").isEmpty() ? null : hw.get(DcMotorEx.class, s("m2"));
        servo = null; cr = null; feeder = null;
        if (s("kind").equals("motor")) feeder = hw.get(DcMotor.class, s("fd"));
        else if (s("kind").equals("cr")) cr = hw.get(CRServo.class, s("fd"));
        else servo = hw.get(Servo.class, s("fd"));
        for (DcMotorEx m : new DcMotorEx[]{one, two}) if (m != null) m.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
        directions();
        feed(false);
    }

    private void directions() {
        one.setDirection(yes("r1") ? DcMotorSimple.Direction.REVERSE : DcMotorSimple.Direction.FORWARD);
        if (two != null) two.setDirection(yes("r2") ? DcMotorSimple.Direction.REVERSE : DcMotorSimple.Direction.FORWARD);
    }

    private void mode(DcMotor.RunMode m) {
        one.setMode(m);
        if (two != null) two.setMode(m);
    }

    // ---- the check before the first shot: does everything turn the right way, and is the speed measured?
    @Override
    boolean begin(ShotPage page) {
        connect();
        if (!yes("checked")) {
            // Without the encoder in the loop: with a wrong sign the hub would give full power.
            mode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
            if (!check(page)) { setPower(0, 0); feed(false); return false; }
            p.setProperty("checked", "1");
            store();
        }
        mode(DcMotor.RunMode.RUN_USING_ENCODER);
        return true;
    }

    private void setPower(double a, double b) {
        one.setPower(a);
        if (two != null) two.setPower(b);
    }

    private boolean check(ShotPage page) {
        // ask -> spin1 (-> coast -> spin2) -> turns or a fault -> feed -> fed (-> back, if the robot knows where it is) -> done
        String at = "ask";
        double first = 0, second = 0, own = 0;
        boolean a = true, b = true, lb = true;
        ElapsedTime t = new ElapsedTime();
        while (opModeIsActive() && !page.stopped()) {
            String c = page.command();
            if (c == null) c = gamepad1.a && !a ? "yes" : gamepad1.b && !b ? "no" : gamepad1.left_bumper && !lb ? "test" : "";
            boolean byPad = gamepad1.a || gamepad1.b || gamepad1.left_bumper || pad && !at.equals("ask");
            a = gamepad1.a; b = gamepad1.b; lb = gamepad1.left_bumper;
            boolean moving = at.startsWith("spin") || at.equals("coast") || at.equals("feeding");
            pad = moving ? pad : byPad && !c.isEmpty();
            if (moving && !pad && !page.present()) { setPower(0, 0); feed(false); at = at.equals("feeding") ? "feed" : "ask"; }
            double sec = t.seconds();
            if (!moving) {
                boolean feedPart = at.equals("feed") || at.equals("fed");
                if (!feedPart && (c.equals("spin") || c.equals("test"))) { at = "spin1"; t.reset(); setPower(.3, 0); }
                else if (feedPart && (c.equals("feedtest") || c.equals("test"))) { at = "feeding"; t.reset(); feed(true); }
                else if (at.equals("turns") && c.equals("yes")) at = "feed";
                else if (at.equals("turns") && c.equals("no")) { flip("r1"); if (two != null) flip("r2"); directions(); at = "ask"; }
                else if (at.equals("fed") && c.equals("yes")) { if (pose() == null) return true; at = "back"; }
                else if (at.equals("back") && c.equals("yes")) { placed(); return true; }
                else if (at.equals("fed") && c.equals("no")) {
                    if (servo != null) { String r = s("rest"); p.setProperty("rest", s("push")); p.setProperty("push", r); }
                    else p.setProperty("power", String.valueOf(-d("power")));
                    store();
                    feed(false);
                    at = "feed";
                }
            } else if (at.equals("spin1") && sec > 1.2) {
                first = rpm();
                setPower(0, 0);
                at = Math.abs(first) < 60 ? "noencoder" : first < 0 ? "backwards" : two == null ? "turns" : "coast";
                t.reset();
            } else if (at.equals("coast") && (Math.abs(rpm()) < 60 && sec > .3 || sec > 8)) {
                at = "spin2";
                t.reset();
                setPower(0, .3);
            } else if (at.equals("spin2") && sec > 1.2) {
                second = rpm();
                own = speed(two);
                setPower(0, 0);
                at = Math.abs(own) < 60 ? "noencoder2" : own < 0 ? "backwards2" : "turns";
                swap = at.equals("turns") && second < -60;      // it turned the first motor backwards: they would fight
                if (swap) { flip("r2"); directions(); }
            } else if (at.equals("feeding") && sec > feedSeconds()) { feed(false); at = "fed"; }

            if (page.watched()) page.show(String.format(Locale.US, "{\"power\":true,\"check\":\"%s\",\"rpm\":%.0f,\"got\":%.0f,\"swapped\":%b,\"kind\":\"%s\"}", at, rpm(), first, swap, s("kind")));
            telemetry.addData("Check", at);
            telemetry.addLine("Use the page: http://192.168.43.1:" + page.port() + ", or LB test, A right, B wrong way");
            telemetry.update();
        }
        return false;
    }
    private boolean pad;        // the gamepad started this test, so no phone is needed

    private void flip(String key) {
        p.setProperty(key, yes(key) ? "0" : "1");
        store();
    }

    @Override
    boolean again(String command) {
        if (!command.equals("recheck")) return false;
        p.remove("checked");
        store();
        return true;
    }
}
