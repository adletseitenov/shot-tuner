package org.firstinspires.ftc.teamcode.tuning;

import com.qualcomm.robotcore.eventloop.opmode.TeleOp;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.util.ElapsedTime;

import org.firstinspires.ftc.teamcode.robot.hardware.Battery;
import org.firstinspires.ftc.teamcode.robot.subsystems.Gate;
import org.firstinspires.ftc.teamcode.robot.subsystems.Intake;
import org.firstinspires.ftc.teamcode.robot.subsystems.ShootSequence;
import org.firstinspires.ftc.teamcode.robot.subsystems.Shooter;
import org.firstinspires.ftc.teamcode.robot.subsystems.Transfer;
import org.firstinspires.ftc.teamcode.shottuner.ShotTable;
import org.firstinspires.ftc.teamcode.shottuner.ShotTunerOpMode;

/**
 * Example from a real robot, FTC 24690 Tailwind: own flywheel controller, a gate that opens before the balls are fed.
 * L2 collects balls. Nothing here drives the robot or the turret.
 */
@TeleOp(name = "Shot Tuner", group = "tuning")
public class TailwindShotTuner extends ShotTunerOpMode {
    private final Shooter shooter = new Shooter();
    private final Intake intake = new Intake();
    private final Transfer transfer = new Transfer();
    private final Gate gate = new Gate();
    private final ElapsedTime opened = new ElapsedTime();
    private double rpm = 0;

    @Override
    protected ShotTable startTable() {
        return new ShotTable(new double[]{86, 135, 143}, new double[]{2330, 2360, 2380});   // cm, turret axis to the cell
    }

    @Override
    protected void setup(HardwareMap hw) {
        Battery.init(hw);
        shooter.init(hw);
        intake.init(hw);
        transfer.init(hw);
        gate.init(hw);
    }

    @Override
    public void runOpMode() {
        boolean lut = Shooter.USE_LUT;
        double manual = Shooter.MANUAL_RPM;
        Shooter.USE_LUT = false;
        try {
            super.runOpMode();
        } finally {             // static fields live on after this program, so the match program must get them back
            Shooter.USE_LUT = lut;
            Shooter.MANUAL_RPM = manual;
        }
    }

    @Override protected double maxRpm() { return Shooter.MAX_RPM; }
    @Override protected double readyRpm() { return Shooter.READY_RPM; }
    @Override protected double rpm() { return rpm; }

    @Override
    protected void setRpm(double target) {
        Battery.update();
        if (target > 0) { Shooter.MANUAL_RPM = target; shooter.on(); } else shooter.off();
        shooter.periodic();
        rpm = shooter.rpm();
    }

    @Override
    protected void feed(boolean on) {
        if (on) {
            if (!gate.isOpen()) { opened.reset(); intake.off(); transfer.hold(); }
            gate.open();
            if (opened.milliseconds() > ShootSequence.OPEN_MS) { intake.feed(); transfer.feed(); }
        } else {
            gate.close();
            if (gamepad1.left_trigger > .3) { intake.in(); transfer.in(); }
            else { intake.off(); transfer.hold(); }
        }
        intake.periodic();
        transfer.periodic();
        gate.periodic();
    }
}
