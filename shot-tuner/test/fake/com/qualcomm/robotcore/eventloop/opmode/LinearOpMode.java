package com.qualcomm.robotcore.eventloop.opmode;
import com.qualcomm.robotcore.hardware.*; import org.firstinspires.ftc.robotcore.external.Telemetry;
public abstract class LinearOpMode extends OpMode { public HardwareMap hardwareMap=new HardwareMap(); public Gamepad gamepad1=new Gamepad(); public Telemetry telemetry=new Telemetry();
  public static Runnable tick; public static volatile boolean started, stopped;
  public final boolean isStarted(){ return started; } public final boolean isStopRequested(){ return stopped; }
  public abstract void runOpMode() throws InterruptedException;
  public final boolean opModeInInit(){ tick.run(); return !started && !stopped; } public final boolean opModeIsActive(){ tick.run(); return started && !stopped; } }
