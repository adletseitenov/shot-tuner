package org.firstinspires.ftc.teamcode.tuning;

import static com.pedropathing.api.Paths.line;

import com.pedropathing.follower.Follower;
import com.pedropathing.follower.ManualDrive;
import com.pedropathing.math.Pose;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.HardwareMap;

import org.firstinspires.ftc.teamcode.pedro.Constants;
import org.firstinspires.ftc.teamcode.shottuner.SimpleShotTuner;

/**
 * Shot Tuner with Pedro Pathing 3: the page shows where the robot is, the sticks drive it, and while X is held it drives
 * to the place by itself. Motors, feeding and the start table come from SimpleShotTuner: fill that in first.
 */
@TeleOp(name = "Shot Tuner + Pedro", group = "tuning")
public class PedroShotTuner extends SimpleShotTuner {
    /** Where the robot really stands when you press INIT. Put it there every time, or the map is wrong. */
    static final Pose START = new Pose(35, 132, Math.toRadians(-90));     // far side, left of the red HIVE, facing the audience

    private Follower follower;
    private double[] going;

    @Override
    protected void setup(HardwareMap hw) {
        super.setup(hw);
        follower = Constants.createFollower(hw);        // from your Pedro Constants
        follower.setPose(START);
    }

    @Override
    protected double[] pose() {
        follower.update();
        Pose p = follower.pose();
        return new double[]{p.x(), p.y(), p.heading()};
    }

    /** false = only the map and the sticks. */
    @Override
    protected boolean canDrive() { return true; }

    @Override
    protected void drive(double[] to) {
        if (to != null && to != going) {
            Pose from = follower.pose(), end = new Pose(to[0], to[1], to[2]);
            if (from.distance(end) < 1) follower.hold(end);     // Pedro throws an error for a line of zero length
            else follower.follow(line(from, end).linear(from, end));
        }
        going = to;
        if (to == null) follower.manual(ManualDrive.fieldCentric(-gamepad1.left_stick_y, -gamepad1.left_stick_x, -gamepad1.right_stick_x, follower.pose().heading()));
    }
}
