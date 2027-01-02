import com.qualcomm.ftccommon.FtcEventLoop;
import com.qualcomm.robotcore.eventloop.opmode.*;
import com.qualcomm.robotcore.hardware.*;
import com.qualcomm.robotcore.util.ElapsedTime;
import org.firstinspires.ftc.robotcore.internal.opmode.*;
import org.firstinspires.ftc.teamcode.shottuner.*;
import java.util.Random;

/** A pretend robot with real-looking motors, for tuning with no code: run.sh Stand, then open the page and press the buttons. */
public class Stand {
    static final Random rnd = new Random(4);
    static volatile double wheel, arm = 0, most = 0;          // rpm of the flywheel, plus = throws the ball out; the servo; top speed so far
    static volatile int balls, places;
    static class Motor implements DcMotorEx {
        double mount, dir = 1, power, velocity; boolean closed, noEncoder, wires; double other;
        Motor(double mount) { this.mount = mount; }
        public void setDirection(DcMotorSimple.Direction d) { dir = d == DcMotorSimple.Direction.REVERSE ? -1 : 1; }
        public void setPower(double p) { power = p; velocity = 0; }
        public void setVelocity(double v) { velocity = v; }
        public double getVelocity() { return noEncoder ? 0 : (mount == 0 ? other : wheel * mount) * dir * (wires ? -1 : 1) * 28 / 60; }
        public void setMode(DcMotor.RunMode m) { closed = m == DcMotor.RunMode.RUN_USING_ENCODER; }
        public void setZeroPowerBehavior(DcMotor.ZeroPowerBehavior z) { }
        /** Torque on the wheel, plus = throws out. */
        double push() {
            double t = velocity * 60 / 28, p = velocity == 0 ? power : Math.max(-1, Math.min(1, t / 6000 + (t - getVelocity() * 60 / 28) / 400));
            return p * dir * mount;
        }
    }
    static Motor left = new Motor(-1), right = new Motor(1), wheelFront = new Motor(0), intake = new Motor(0);
    static double[] at = {9, 103.3, 0};
    static volatile double[] to;

    /** Called in every loop of the program: 20 ms of the pretend world. */
    static void world() {
        double p = left.push() + right.push();
        int n = (left.power != 0 || left.velocity != 0 ? 1 : 0) + (right.power != 0 || right.velocity != 0 ? 1 : 0);
        double goal = n == 0 ? 0 : 6000 * p / n;
        wheel += (goal - wheel) * .05 + (n == 0 ? 0 : 3 * rnd.nextGaussian());
        most = Math.max(most, Math.abs(wheel));
        double[] q = to;
        if (q != null) {
            double dx = q[0] - at[0], dy = q[1] - at[1], d = Math.hypot(dx, dy), k = d < .6 ? 1 : .6 / d, turn = Math.atan2(Math.sin(q[2] - at[2]), Math.cos(q[2] - at[2]));
            at = new double[]{at[0] + dx * k, at[1] + dy * k, at[2] + Math.max(-.05, Math.min(.05, turn))};
        }
    }

    static class Driving extends EasyShotTuner {
        protected double[] pose() { return at; }
        protected boolean canDrive() { return true; }
        protected double robotSize() { return 16; }
        protected void drive(double[] p) { to = p; }
        protected void placed() { places++; }
    }

    static void build(boolean both) {
        HardwareMap.all.put("shooterLeft", left);
        HardwareMap.all.put("shooterRight", right);
        HardwareMap.all.put("leftFront", wheelFront);
        HardwareMap.all.put("intake", intake);
        HardwareMap.all.put("kicker", (Servo) v -> { if (v > .4 && arm <= .4) { balls++; wheel *= .8; } arm = v; });
        LinearOpMode.tick = () -> { world(); ElapsedTime.now = System.nanoTime() / 1e9; try { Thread.sleep(20); } catch (InterruptedException e) { LinearOpMode.stopped = true; } };
        OpModeManagerImpl.programs.put("Shot Tuner", both ? Driving::new : EasyShotTuner::new);
        OpModeManagerImpl.programs.put("Match", () -> new LinearOpMode() { public void runOpMode() { while (opModeInInit() || opModeIsActive()) { } } });
        for (String s : new String[]{"Match", "Shot Tuner"}) RegisteredOpModes.all.add(new OpModeMeta(s));
        ShotLauncher.attach(null, new FtcEventLoop());
    }

    public static void main(String[] a) throws Exception {
        build(!"none".equals(System.getProperty("robot")));
        System.out.println("Open http://localhost:24690   Ctrl+C to stop");
        Thread.sleep(Long.MAX_VALUE);
    }
}
