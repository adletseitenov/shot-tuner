package org.firstinspires.ftc.teamcode.shottuner;

import android.content.Context;

import com.qualcomm.ftccommon.FtcEventLoop;
import com.qualcomm.robotcore.eventloop.opmode.OpMode;
import com.qualcomm.robotcore.eventloop.opmode.OpModeManager;
import com.qualcomm.robotcore.eventloop.opmode.OpModeManagerImpl;
import com.qualcomm.robotcore.robot.RobotState;

import org.firstinspires.ftc.ftccommon.external.OnCreateEventLoop;
import org.firstinspires.ftc.robotcore.internal.network.NetworkConnectionHandler;
import org.firstinspires.ftc.robotcore.internal.opmode.OpModeMeta;
import org.firstinspires.ftc.robotcore.internal.opmode.RegisteredOpModes;
import org.firstinspires.ftc.robotcore.internal.system.AppUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Keeps the page open while no program runs, so that Shot Tuner can be started from it: http://192.168.43.1:24690
 * As soon as any program runs, in a match too, this page is closed. It starts only programs named "Shot Tuner...".
 */
public final class ShotLauncher {
    /** At an event robots may not offer such a page: set this to false and no page is opened at all. */
    public static boolean ON = true;

    private static volatile OpModeManagerImpl manager;
    private static volatile Thread thread;

    private ShotLauncher() { }

    /** The Robot Controller app calls this when the robot starts or restarts. */
    @OnCreateEventLoop
    public static void attach(Context context, FtcEventLoop eventLoop) {
        manager = eventLoop.getOpModeManager();
        Thread old = thread;
        if (old != null) old.interrupt();
        thread = null;
        if (!ON) return;
        Thread t = new Thread(ShotLauncher::run, "shot-tuner-launcher");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        thread = t;
        t.start();
    }

    private static void run() {
        ShotPage page = null;
        try {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    boolean idle = OpModeManager.DEFAULT_OP_MODE_NAME.equals(manager.getActiveOpModeName());
                    if (!idle && page != null) { page.close(); page = null; }
                    if (idle && page == null) {
                        page = new ShotPage();
                        page.open(1);
                        if (page.port() == 0) page = null;      // still taken: try again
                    }
                    if (page != null) {
                        List<String> tuners = tuners();
                        boolean ready = manager.getRobotState() == RobotState.RUNNING && driverStation();
                        StringBuilder s = new StringBuilder();
                        for (String n : tuners) s.append(s.length() > 0 ? "," : "").append(ShotPage.quote(n));
                        page.show("{\"off\":true,\"ds\":" + ready + ",\"tuners\":[" + s + "]}");
                        for (String c; (c = page.command()) != null; ) {
                            if (!c.startsWith("open ") || !ready) continue;
                            int i = Integer.parseInt(c.substring(5));
                            if (i >= tuners.size()) continue;
                            page.close();
                            page = null;
                            manager.initOpMode(tuners.get(i));
                            Thread.sleep(1000);      // until the robot says that it runs
                            break;
                        }
                    }
                } catch (RuntimeException | Error e) {     // never the robot's problem
                    if (page != null) page.close();
                    page = null;
                }
                Thread.sleep(page != null && page.watched() ? 50 : 250);
            }
        } catch (InterruptedException ignored) {
        } finally {
            if (page != null) page.close();
        }
    }

    /** Without a Driver Station nobody could stop the robot if the page fails. */
    static boolean driverStation() { return NetworkConnectionHandler.getInstance().isPeerConnected(); }

    private static List<String> tuners() {
        List<String> names = new ArrayList<>();
        for (OpModeMeta m : RegisteredOpModes.getInstance().getOpModes()) if (m.name.startsWith("Shot Tuner")) names.add(m.name);
        Collections.sort(names);
        return names;
    }

    private static OpModeManagerImpl manager() {
        OpModeManagerImpl m = manager;
        return m != null ? m : OpModeManagerImpl.getOpModeManagerOfActivity(AppUtil.getInstance().getRootActivity());
    }

    /** Like START on the Driver Station. */
    static void start(OpMode me) {
        OpModeManagerImpl m = manager();
        if (m.getActiveOpMode() == me && driverStation()) m.startActiveOpMode();
    }

    /** Like STOP on the Driver Station. */
    static void stop(OpMode me) { manager().requestOpModeStop(me); }
}
