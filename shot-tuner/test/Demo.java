import com.qualcomm.robotcore.eventloop.opmode.LinearOpMode;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.util.Random;

/** A pretend robot on this PC: open the address printed here and answer. What each ball did is printed here. */
public class Demo extends ShotTunerOpMode {
    private double target, now;
    private boolean was;
    private final Random rnd = new Random();
    private final double wrong = .93 + .14 * rnd.nextDouble();     // this shooter differs from the table by up to 7 %
    private String said = "";
    private double[] at = {20, 110, 1};
    private final String how = System.getProperty("robot", "auto");     // auto = drives by itself, hand = pushed by hand, none = no localization
    protected double[] pose() { return how.equals("none") ? null : at; }
    protected boolean canDrive() { return how.equals("auto"); }
    protected double robotSize() { return 16; }
    protected void drive(double[] to) { if (to != null) go(to); }
    private void go(double[] to) {
        double dx = to[0] - at[0], dy = to[1] - at[1], d = Math.hypot(dx, dy), k = d < .6 ? 1 : .6 / d, turn = Math.atan2(Math.sin(to[2] - at[2]), Math.cos(to[2] - at[2]));
        at = new double[]{at[0] + dx * k, at[1] + dy * k, at[2] + Math.max(-.05, Math.min(.05, turn))};
    }

    protected void setup(HardwareMap h) { }
    protected ShotTable startTable() { return new ShotTable(new double[]{85, 90, 100, 120, 150, 220}, new double[]{2381, 2315, 2265, 2291, 2423, 2822}); }
    protected void setRpm(double r) { target = r; now += (r - now) * .04; }
    protected double rpm() { return now + 8 * rnd.nextGaussian(); }
    protected void feed(boolean on) {
        if (on && !was) {
            String s = telemetry.shown;
            double d = Double.parseDouble(s.replaceAll("(?s).*stand at (\\d+).*", "$1")), best = startTable().rpm(d) * wrong, r = target * (1 + .012 * rnd.nextGaussian());
            System.out.println("ball at " + Math.round(d) + " cm, " + Math.round(target) + " rpm: " + (r < best * .965 ? "SHORT" : r > best * 1.035 ? "LONG" : "SCORED"));
            now *= .9;
        }
        was = on;
    }

    /** The place on the Driver Station screen, as field inches; null while there is none. */
    private double[] place() {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("tile (\\d) from the left, (\\d) from the audience, (\\d+) cm from its left and (\\d+) cm").matcher(telemetry.shown);
        if (!m.find()) return null;
        double x = (Integer.parseInt(m.group(1)) - 1) * Field.TILE + Integer.parseInt(m.group(3)) / 2.54, y = (Integer.parseInt(m.group(2)) - 1) * Field.TILE + Integer.parseInt(m.group(4)) / 2.54;
        return new double[]{x, y, Math.atan2((y > 70 ? 80.75 : 60.75) - y, (telemetry.shown.contains("Red HIVE") ? 58 : 83.5) - x)};
    }

    public static void main(String[] a) {
        final Demo d = new Demo();
        final long start = System.nanoTime();
        LinearOpMode.tick = () -> {
            try { Thread.sleep(20); } catch (InterruptedException e) { LinearOpMode.stopped = true; }
            double t = ElapsedTime.now = (System.nanoTime() - start) / 1e9;
            if (!LinearOpMode.started && t > 1) System.out.println(d.telemetry.shown.replaceAll("(?s).*192.168.43.1:(\\d+).*", "Open http://localhost:$1"));
            LinearOpMode.started = t > 1;
            d.gamepad1.left_bumper = t > 1.5 && t < 1.7;
            // the pretend driver shoots when the last ball has an answer and the flywheel is ready
            String s = d.telemetry.shown;
            String shots = s.contains("Shots here") ? s.replaceAll("(?s).*(stand at \\d+).*(Shots here: \\d+).*", "$1$2") : d.said;
            double[] to = d.place();
            boolean there = to == null || d.pose() == null || Math.hypot(to[0] - d.at[0], to[1] - d.at[1]) < 1.5 && Math.abs(Math.sin(to[2] - d.at[2])) < .05;
            d.gamepad1.x = t > 4 && !there && !s.contains("Cannot drive");
            if (t > 4 && !there && (d.how.equals("hand") || s.contains("Cannot drive"))) d.go(to);
            boolean go = there && s.contains("rpm  READY") && !shots.equals(d.said) && !s.contains("DONE");
            d.gamepad1.right_trigger = go ? 1 : 0;
            if (go && d.was) d.said = shots;
        };
        System.out.println("Ctrl+C to stop");
        d.runOpMode();
    }
}
