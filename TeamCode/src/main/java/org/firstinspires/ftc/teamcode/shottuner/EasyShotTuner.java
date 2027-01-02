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
 * buttons. The robot remembers the form. One or two flywheel motors and up to three motors or servos that feed the ball:
 * intake, transfer, gate. Anything else: see SimpleShotTuner.
 */
@TeleOp(name = "Shot Tuner", group = "tuning")
public class EasyShotTuner extends ShotTunerOpMode {
    private static final Pattern NUMBER = Pattern.compile("\\d+(\\.\\d+)?");
    private static final List<String> KEYS = Arrays.asList("n", "m1", "m2", "wk", "wheel", "grip", "ticks", "gear", "zm", "zw", "f1", "a1", "b1", "f2", "a2", "b2", "f3", "a3", "b3", "time", "max", "unit", "len", "wid", "sh", "sf", "sl", "table");
    /** A change of these needs a new check of the motors. */
    private static final List<String> WIRING = Arrays.asList("m1", "m2", "ticks", "gear", "zm", "zw", "f1", "a1", "b1", "f2", "a2", "b2", "f3", "a3", "b3");
    /** Until you have a table: a shooter with a 96 mm wheel. Another wheel needs other rpm for the same speed of the ball. */
    private static final double[] EXAMPLE_CM = {85, 100, 120, 150, 200}, EXAMPLE_RPM = {2380, 2265, 2290, 2425, 2700};
    private static final double EXAMPLE_WHEEL = 96, EXAMPLE_GRIP = 95, GATE = .15;

    private final Properties p = new Properties();
    private HardwareMap hw;
    private Set<String> motors = new TreeSet<>(), servos = new TreeSet<>(), crs = new TreeSet<>();
    private DcMotorEx one, two;
    private final Object[] feeders = new Object[3];     // Servo, CRServo or DcMotor, in the order of the form
    private final ElapsedTime fed = new ElapsedTime();
    private boolean feeding;
    private ShotTable table;
    private boolean swap;       // the second motor was found to work against the first one

    // ---- the form
    @Override
    protected void setup(HardwareMap hw) {
        this.hw = hw;
        motors = new TreeSet<>(hw.getAllNames(DcMotorEx.class));
        servos = new TreeSet<>(hw.getAllNames(Servo.class));
        crs = new TreeSet<>(hw.getAllNames(CRServo.class));
        String[] first = {"n", "1", "grip", "95", "ticks", "28", "gear", "0", "time", "0.4", "unit", "cm", "len", "457", "wid", "457", "sh", "0", "sf", "0", "sl", "0"};
        for (int i = 0; i < first.length; i += 2) p.setProperty(first[i], first[i + 1]);
        try (InputStream in = new FileInputStream(setupFile())) { p.load(in); } catch (IOException | RuntimeException ignored) { }
        if (!s("m2").isEmpty()) p.setProperty("n", "2");
        if (p.containsKey("fd")) {      // the form of v0.3.0
            boolean servo = s("kind").equals("servo");
            p.setProperty("f1", s("fd")); p.setProperty("a1", servo ? s("rest") : ""); p.setProperty("b1", s(servo ? "push" : "power"));
            double ratio = d("ratio");
            if (ratio > 0 && ratio != 1) { p.setProperty("gear", "1"); p.setProperty("zm", "100"); p.setProperty("zw", String.valueOf(Math.round(ratio * 100))); }
            p.remove("fd");
        }
        read();
    }

    private static File setupFile() { return new File(file("x").getParentFile(), "setup.properties"); }

    @Override
    boolean fill(String key, String value) {
        if (!KEYS.contains(key) || value.length() > 1500) return false;
        value = value.trim();
        if (value.equals(s(key))) return false;
        p.setProperty(key, value);
        if (key.equals("wk")) p.setProperty("wheel", value.contains("|") ? value.substring(value.indexOf('|') + 1) : "");    // "goBILDA Hogback|96"
        if (key.equals("n") && !value.equals("2")) { p.setProperty("m2", ""); p.remove("checked"); }
        if (key.equals("m2") && !value.isEmpty()) p.setProperty("n", "2");
        if (key.equals("m2") || key.equals("m1")) p.setProperty("r2", yes("r1") ? "0" : "1");      // two motors of one wheel mostly look at each other
        if (key.matches("f[123]")) {        // a servo's positions only you know
            p.setProperty("a" + key.charAt(1), "");
            p.setProperty("b" + key.charAt(1), value.isEmpty() || servos.contains(value) ? "" : "1");
        }
        if (WIRING.contains(key)) p.remove("checked");
        store();
        read();
        return key.equals("table") || key.equals("unit") || key.equals("wheel") || key.equals("wk") || key.equals("grip");
    }

    private void read() {
        table = null;
        if (!s("table").isEmpty()) { table = parse(s("table")); return; }
        double wheel = d("wheel"), cm = unit().equals("in") ? 1 / 2.54 : 1;
        if (!(wheel >= 30 && wheel <= 250) || !gripFine()) return;
        double[] x = EXAMPLE_CM.clone(), r = EXAMPLE_RPM.clone();
        for (int i = 0; i < x.length; i++) { x[i] = Math.round(x[i] * cm); r[i] = Math.round(r[i] * EXAMPLE_WHEEL / wheel * EXAMPLE_GRIP / d("grip") / 10) * 10; }
        table = new ShotTable(x, r);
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
    private boolean gripFine() { return d("grip") >= 30 && d("grip") <= 120; }
    private boolean isServo(int i) { return servos.contains(s("f" + i)) && !motors.contains(s("f" + i)); }

    @Override
    String missing() {
        if (!motors.contains(s("m1"))) return "m1";
        if (s("n").equals("2") && (!motors.contains(s("m2")) || s("m2").equals(s("m1")))) return "m2";
        if (!gripFine()) return "grip";
        if (s("table").isEmpty() && s("wk").isEmpty() && s("wheel").isEmpty()) return "wk";
        if (s("table").isEmpty() && table == null || !s("wheel").isEmpty() && !(d("wheel") >= 30 && d("wheel") <= 250)) return "wheel";
        if (!(d("ticks") >= 1 && d("ticks") <= 100000)) return "ticks";
        if (yes("gear")) {
            if (!(d("zm") >= 1 && d("zm") <= 1000)) return "zm";
            if (!(d("zw") >= 1 && d("zw") <= 1000) || !(ratio() >= .05 && ratio() <= 20)) return "zw";
        }
        boolean any = false;
        for (int i = 1; i <= 3; i++) {
            String n = s("f" + i);
            if (n.isEmpty()) continue;
            any = true;
            if (!motors.contains(n) && !servos.contains(n) && !crs.contains(n) || n.equals(s("m1")) || n.equals(s("m2"))) return "f" + i;
            for (int k = 1; k < i; k++) if (n.equals(s("f" + k))) return "f" + i;
            if (isServo(i)) {
                if (!(d("a" + i) >= 0 && d("a" + i) <= 1)) return "a" + i;
                if (!(d("b" + i) >= 0 && d("b" + i) <= 1) || d("b" + i) == d("a" + i)) return "b" + i;
            } else if (!(Math.abs(d("b" + i)) >= .05 && Math.abs(d("b" + i)) <= 1)) return "b" + i;
        }
        if (!any) return "f1";
        if (!(d("time") >= .05 && d("time") <= 3)) return "time";
        if (!s("max").isEmpty() && !(d("max") >= 300 && d("max") <= 30000)) return "max";
        for (String k : new String[]{"len", "wid"}) if (!(d(k) >= 150 && d(k) <= 1000)) return k;
        if (!(Math.abs(d("sf")) <= d("len") / 2)) return "sf";
        if (!(Math.abs(d("sl")) <= d("wid") / 2)) return "sl";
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
    @Override
    protected double robotLength() { return mm("len", 457); }
    @Override
    protected double robotWidth() { return mm("wid", 457); }
    @Override
    protected double shooterHeading() { return Double.isNaN(d("sh")) ? 0 : d("sh"); }
    @Override
    protected double shooterForward() { return mm("sf", 0); }
    @Override
    protected double shooterLeft() { return mm("sl", 0); }
    /** The form is in millimetres, the map in inches. While a field is empty or wrong, the usual value. */
    private double mm(String key, double usual) { return (Math.abs(d(key)) <= 1000 ? d(key) : usual) / 25.4; }
    /** One file for each unit, so that inches are never read as centimetres. */
    @Override
    protected String tableName() { return unit().equals("in") ? "shooter-in" : "shooter"; }
    @Override
    protected double feedSeconds() { return d("time") + (gate() ? GATE : 0); }
    /** The page says how many balls flew: 0 = feed longer, 2 = shorter. */
    @Override
    protected void balls(int n) {
        p.setProperty("time", String.format(Locale.US, "%.2f", Math.max(.1, Math.min(3, d("time") + (n == 0 ? .1 : -.1)))));
        store();
    }
    /** Motor turns for one turn of the wheel. */
    private double ratio() { return yes("gear") ? d("zw") / d("zm") : 1; }
    private double ticks() { return d("ticks") * ratio(); }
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

    /** A servo together with a motor: the servo opens the way first. */
    private boolean gate() {
        boolean servo = false, other = false;
        for (Object f : feeders) { servo |= f instanceof Servo; other |= f != null && !(f instanceof Servo); }
        return servo && other;
    }

    @Override
    protected void feed(boolean on) {
        if (on && !feeding) fed.reset();
        feeding = on;
        for (int i = 0; i < 3; i++) feed(i, on, on && (!gate() || fed.seconds() > GATE));
    }

    private void feed(int i, boolean open, boolean run) {
        Object f = feeders[i];
        if (f instanceof Servo) ((Servo) f).setPosition(d((open ? "b" : "a") + (i + 1)));
        else if (f != null) ((DcMotorSimple) f).setPower(run ? d("b" + (i + 1)) : 0);
    }

    private void connect() {
        one = hw.get(DcMotorEx.class, s("m1"));
        two = s("m2").isEmpty() ? null : hw.get(DcMotorEx.class, s("m2"));
        for (int i = 0; i < 3; i++) {
            String n = s("f" + (i + 1));
            feeders[i] = n.isEmpty() ? null : motors.contains(n) ? hw.get(DcMotor.class, n) : servos.contains(n) ? hw.get(Servo.class, n) : hw.get(CRServo.class, n);
        }
        directions();
        feed(false);
    }

    private void stopping(DcMotor.ZeroPowerBehavior z) {
        one.setZeroPowerBehavior(z);
        if (two != null) two.setZeroPowerBehavior(z);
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
            stopping(DcMotor.ZeroPowerBehavior.BRAKE);      // so that nobody waits for the wheel
            boolean fine = check(page);
            setPower(0);
            feed(false);
            if (!fine) return false;
            p.setProperty("checked", "1");
            store();
        }
        mode(DcMotor.RunMode.RUN_USING_ENCODER);
        stopping(DcMotor.ZeroPowerBehavior.FLOAT);
        return true;
    }

    private void setPower(double power) {
        one.setPower(power);
        if (two != null) two.setPower(power);
    }

    /** A motor without a gearbox would make less than 300 rpm. With a gearbox the encoder still sits on the motor, so it is the same number. */
    private static boolean still(DcMotorEx m) { return m == null || Math.abs(m.getVelocity()) < 140; }

    private int next(int i) {
        do i++; while (i < 3 && feeders[i] == null);
        return i;
    }

    private boolean check(ShotPage page) {
        // ask -> wait -> spin -> turns or a fault -> for each part that feeds: feed -> feeding -> fed (-> back, if the robot knows where it is) -> done
        String at = "ask";
        double got = 0;
        int part = next(-1);
        boolean a = true, b = true, lb = true, flipped = false;
        ElapsedTime t = new ElapsedTime();
        while (opModeIsActive() && !page.stopped()) {
            String c = page.command();
            if (c == null) c = gamepad1.a && !a ? "yes" : gamepad1.b && !b ? "no" : gamepad1.left_bumper && !lb ? "test" : "";
            boolean byPad = gamepad1.a || gamepad1.b || gamepad1.left_bumper;
            a = gamepad1.a; b = gamepad1.b; lb = gamepad1.left_bumper;
            boolean moving = at.equals("wait") || at.equals("spin") || at.equals("feeding");
            if (!moving) pad = byPad && !c.isEmpty();
            if (moving && !pad && !page.present()) { setPower(0); feed(false); at = at.equals("feeding") ? "feed" : "ask"; moving = false; }
            double sec = t.seconds();
            if (!moving) {
                boolean feedPart = at.equals("feed") || at.equals("fed");
                if (!feedPart && !at.equals("back") && (c.equals("spin") || c.equals("test"))) { at = "wait"; flipped = false; swap = false; t.reset(); }
                else if (feedPart && (c.equals("feedtest") || c.equals("test"))) { at = "feeding"; t.reset(); feed(part, true, true); }
                else if (at.equals("turns") && c.equals("yes")) at = "feed";
                else if (at.equals("turns") && c.equals("no")) { flip("r1"); if (two != null) flip("r2"); directions(); at = "ask"; }
                else if (at.equals("turns") && c.equals("split") && two != null) { flip("r2"); directions(); at = "ask"; }
                else if (at.equals("back") && c.equals("yes")) { placed(); return true; }
                else if (at.equals("fed") && c.equals("yes")) {
                    part = next(part);
                    if (part < 3) at = "feed";
                    else if (pose() == null) return true;
                    else at = "back";
                } else if (at.equals("fed") && c.equals("no")) {
                    String x = "a" + (part + 1), y = "b" + (part + 1), old = s(y);
                    if (feeders[part] instanceof Servo) { p.setProperty(y, s(x)); p.setProperty(x, old); }
                    else p.setProperty(y, String.valueOf(-d(y)));
                    store();
                    feed(false);
                    at = "feed";
                }
            } else if (at.equals("wait")) {     // a wheel that still turns from the last time would spoil the answer
                if (still(one) && still(two)) { at = "spin"; t.reset(); setPower(.3); }
            } else if (at.equals("spin") && sec > 1.2) {
                got = rpm();
                setPower(0);
                t.reset();
                if (still(one) && still(two)) {
                    if (two != null && !flipped) { flipped = true; flip("r2"); directions(); at = "wait"; }        // they hold each other: turn one round and try again
                    else { if (flipped) { flip("r2"); directions(); } at = "noencoder"; }
                } else at = still(one) ? "noencoder" : one.getVelocity() < 0 ? "backwards" : two == null ? "turns" : still(two) ? "noencoder2" : two.getVelocity() < 0 ? "backwards2" : "turns";
                swap = flipped && at.equals("turns");
            } else if (at.equals("feeding") && sec > Math.max(.4, d("time"))) { feed(false); at = "fed"; }

            if (page.watched()) page.show(String.format(Locale.US, "{\"power\":true,\"check\":\"%s\",\"rpm\":%.0f,\"got\":%.0f,\"swapped\":%b,\"two\":%b,\"part\":%s,\"servo\":%b}",
                    at, rpm(), got, swap, two != null, ShotPage.quote(part < 3 ? s("f" + (part + 1)) : ""), part < 3 && feeders[part] instanceof Servo));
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
