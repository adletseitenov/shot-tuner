package org.firstinspires.ftc.teamcode.shottuner;

import com.qualcomm.robotcore.eventloop.opmode.Disabled;
import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;

/**
 * For a shooter that the form on the page cannot describe: write it in code. This example has one flywheel motor and one
 * feeding motor. Change the names and numbers to yours and remove @Disabled.
 */
@Disabled
@TeleOp(name = "Shot Tuner (code)", group = "tuning")
public class SimpleShotTuner extends ShotTunerOpMode {
    // Encoder ticks per turn of the FLYWHEEL = motor ticks per turn * motor turns / flywheel turns.
    // goBILDA 6000 rpm motor: 28 at 1:1, 28 / 1.5 when the flywheel turns 1.5 times faster than the motor.
    // An 8192-tick encoder is too fine here: the hub cannot hold more than 240 rpm with it.
    static final double TICKS_PER_REV = 28;

    private DcMotorEx flywheel;
    private DcMotor feeder;

    @Override
    protected ShotTable startTable() {
        return new ShotTable(new double[]{60, 120, 200}, new double[]{2400, 2600, 3200});   // replace this line with yours
    }

    /** The rpm your flywheel really reaches at full power, or a little less. Too high: READY may never come. */
    @Override
    protected double maxRpm() { return 5500; }

    @Override
    protected void setup(HardwareMap hw) {
        flywheel = hw.get(DcMotorEx.class, "shooter");
        feeder = hw.get(DcMotor.class, "feeder");
        // flywheel.setDirection(DcMotorSimple.Direction.REVERSE);     // if it spins the wrong way
        flywheel.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
        flywheel.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.FLOAT);
    }

    @Override
    protected void setRpm(double rpm) {
        if (rpm > 0) flywheel.setVelocity(rpm * TICKS_PER_REV / 60);
        else flywheel.setPower(0);
    }

    @Override
    protected double rpm() { return flywheel.getVelocity() * 60 / TICKS_PER_REV; }

    @Override
    protected void feed(boolean on) { feeder.setPower(on ? 1 : 0); }
}
