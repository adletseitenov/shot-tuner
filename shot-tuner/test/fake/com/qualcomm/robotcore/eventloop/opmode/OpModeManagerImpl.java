package com.qualcomm.robotcore.eventloop.opmode;
import com.qualcomm.robotcore.robot.RobotState;
import java.util.*;
import java.util.function.Supplier;
/** Runs one pretend program at a time, as the Robot Controller app does. */
public class OpModeManagerImpl implements OpModeManager {
    public static final OpModeManagerImpl ONE = new OpModeManagerImpl();
    public static Map<String, Supplier<LinearOpMode>> programs = new HashMap<>();
    public static volatile RobotState state = RobotState.RUNNING;
    public static volatile Throwable crash;
    private volatile String name = DEFAULT_OP_MODE_NAME;
    public volatile LinearOpMode active;
    private Thread thread;
    public static OpModeManagerImpl getOpModeManagerOfActivity(android.app.Activity a) { return ONE; }
    public RobotState getRobotState() { return state; }
    public String getActiveOpModeName() { return name; }
    public OpMode getActiveOpMode() { return active; }
    public synchronized void initOpMode(String n) {
        LinearOpMode.stopped = true;
        try { if (thread != null) thread.join(3000); } catch (InterruptedException e) { return; }
        LinearOpMode.started = LinearOpMode.stopped = false;
        name = n;
        LinearOpMode o = active = programs.containsKey(n) ? programs.get(n).get() : null;
        if (o == null) return;
        thread = new Thread(() -> { try { o.runOpMode(); } catch (Throwable e) { crash = e; e.printStackTrace(); } });
        thread.setDaemon(true);
        thread.start();
    }
    public void startActiveOpMode() { LinearOpMode.started = true; }
    public void requestOpModeStop(OpMode o) { if (o == active) new Thread(() -> initOpMode(DEFAULT_OP_MODE_NAME)).start(); }
}
