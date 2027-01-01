package org.firstinspires.ftc.teamcode.shottuner;

import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.HardwareMap;

/** Example for one flywheel motor and one feeding motor. Change the names and numbers to yours. */
@TeleOp(name = "Shot Tuner", group = "tuning")
public class SimpleShotTuner extends ShotTunerOpMode {
    static final double TICKS_PER_REV = 28;     // encoder ticks per turn of the FLYWHEEL: 28 for a bare motor, 1:1

    private DcMotorEx flywheel;
    private DcMotor feeder;

    @Override
    protected ShotTable startTable() {
        return new ShotTable(new double[]{60, 120, 200}, new double[]{2400, 2600, 3200});   // put your own numbers here
    }

    @Override
    protected void setup(HardwareMap hw) {
        flywheel = hw.get(DcMotorEx.class, "shooter");
        feeder = hw.get(DcMotor.class, "feeder");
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
