# Shot Tuner: shooter table tuning for FTC

Helps you build the table "distance → flywheel rpm". You shoot and press "scored", "short" or "long", and it tells you which rpm to try next.

Made by FTC team 24690 Tailwind. [На русском](README.ru.md)

> **Status: beta.** Checked on a PC and in simulation, not yet on a real robot. Try it at practice first.

**You need:** an Android Studio project, an encoder on the flywheel motor, and a flywheel that holds the speed you set.

## Start

No code needed for one or two flywheel motors and up to three motors or servos that feed the ball: transfer, intake, gate.

1. Download the [zip](https://github.com/adletseitenov/shot-tuner/releases/latest/download/shot-tuner.zip), unpack it into the root of your FtcRobotController project, so that its `TeamCode` folder merges with yours, and load the code onto the robot.
2. Optional, but better: work out a start table on the [website](https://tailwind-hive-shot.vercel.app) while you still have internet. Enter your own robot there first, or you will copy our robot's numbers. Then press "Copy the table for Shot Tuner". Without it the page starts from an example table for the diameter of your wheel.
3. Connect the Driver Station as usual. Connect a laptop to the robot's Wi-Fi and open `http://192.168.43.1:24690` (on an Android phone as Robot Controller: `http://192.168.49.1:24690`).
4. Press "Start tuning the shooter" and fill in the form: which motors, which wheel (goBILDA Hogback, Rhino, Gecko, REV, AndyMark, or your own diameter), what feeds the ball. Names are chosen from your robot configuration. The robot remembers it.
5. Press Start. The first time the page checks the motors: it turns the flywheel slowly, sees whether the speed is measured, and shows two moving pictures: choose the one that looks like your wheel. If two motors hold each other, it turns one round by itself. Then it tries every part that feeds, one at a time.
6. Then the page tells you what to do: put the robot on the place, start the flywheel, Shoot, answer. No ball came out, or two? Press that button and the feeding time changes. At the end save and copy the table.

**Grip and weight of the wheel:** you need not know them. How well the rubber grips changes the rpm, and the shots find that. The weight shows in how much a ball slows the flywheel: after every shot the page shows the slowdown and how soon the next ball can go.

The page opens by itself whenever no program is running, and closes as soon as any program starts. Everything can also be done from the Driver Station and the gamepad.

## Your own shooter in code

For a shooter that the form cannot describe (feeding in several steps, your own class): open `SimpleShotTuner.java`, remove `@Disabled` and enter the motors, `TICKS_PER_REV` (encoder ticks per turn of the **flywheel**), `maxRpm()` and the start table. It appears as **Shot Tuner (code)**. There the page only shows things and takes answers, and you shoot with the gamepad. To allow the buttons on the page too, return `true` from `fromPage()`.

<details><summary>Two motors, a servo, your own shooter class, odometry, inches</summary>

Change the methods in `SimpleShotTuner.java`:

```java
// Two motors: reverse one in setup(), set the speed of both in setRpm()
right.setDirection(DcMotorSimple.Direction.REVERSE);

// A servo pushes one ball
protected void feed(boolean on) { pusher.setPosition(on ? PUSH : BACK); }

// Your own class that works in ticks per second
protected void setRpm(double rpm) { shooter.setTarget(rpm * TICKS_PER_REV / 60); shooter.update(); }
protected double rpm() { return shooter.getVelocity() * 60 / TICKS_PER_REV; }

// Inches instead of centimetres
protected String unit() { return "in"; }
protected double distanceStep() { return 2; }
```

Already have an InterpLUT? Put its numbers into `startTable()`. If they are in ticks per second: rpm = ticks × 60 / `TICKS_PER_REV`.

Feeding in several steps: see `examples/TailwindShotTuner.java`. It is for reading only and does not compile without our robot's classes.
</details>

## See the robot on the map

Without localization (the robot does not know where it is) the map already shows where to put the robot: which tile and how far from its edges. Give it the robot's position, and you also see the robot move, how far it still has to go, and the distance is worked out by itself.

```java
// {x, y, heading}: Pedro Pathing field coordinates, inches and radians. Called every loop, also before START
protected double[] pose() {
    follower.update();
    return new double[]{follower.pose().x(), follower.pose().y(), follower.pose().heading()};     // Pedro 3
}
```

- **Pedro Pathing 3:** copy `examples/PedroShotTuner.java` next to your code: it uses your `Constants`. Put the robot on `START` before you begin. On the page choose **Shot Tuner + Pedro**. The sticks drive it, and while you hold the button on the page or X (□) the robot drives to the place by itself.
- **Pedro 2:** `follower.getPose().getX()`, `getY()`, `getHeading()`.
- **Road Runner, Pinpoint and others:** 0, 0 must be the corner on the left, as seen from the audience, x to the right, y away from the audience. If your zero is in the middle of the field and the axes point the same way, add 70.75 to both.

Before START check that the robot on the map is where it really stands. If not, the starting pose in your code is wrong.

**Driving by itself** is off until you fill in `drive()` and `canDrive()`. It works only while X or the button on the page is held and stops when you let go. It goes around the HIVE and the FLOWERs, and if it finds no way it stays where it is. But it does not see people and other robots: stay ready to let go.

Shooter not at the front? `shooterHeading()` returns 180 for the back.

The robot's length and width, and where the shooter is, are on the page under **Robot**. In code: `robotLength()`, `robotWidth()`, `shooterForward()`, `shooterLeft()`, inches. Distances are then measured from the shooter, not from the robot's centre, so your match code must do the same:

```java
// pose: {x, y, heading} of the robot's centre. The shooter is 2 in behind it. The result is in inches, times 2.54 = cm
double inches = Field.distance(pose, Field.goal(red, far), -2, 0);
```

## How to measure distance

Along the floor, always between the same two points, both when tuning and in a match. In a table from the website that is from the shooter axis to a point in front of the HIVE centre, 25 cm (10 in) from the field centre line.

Tuning with a tape measure, but the robot works out the distance in a match? Put it in two places and compare the numbers.

## Safety

The page can move the robot, so:

- before you press Start, everybody steps away and puts on safety glasses. Stop the flywheel and wait until it stands still before you load a ball;
- STOP is always on the screen, and on a laptop it is also the space bar. Somebody still holds the Driver Station: its STOP works even without the page;
- if the laptop or phone that started the flywheel disappears, the flywheel stops in about 1.5 seconds and driving in less than half a second;
- **at an event** set `ON = false` in `ShotLauncher.java`: then no page is opened at all.

## Tuning

On the page just follow the line at the top. On a laptop the keys 1, 2, 3 are short, scored, long. The page has its own port, so FTC Dashboard, Panels and Limelight keep working. Below is the same with the gamepad.

Before START choose the mode with X or on the page. B chooses the red or blue HIVE, A its side: take the one the raised cell faces. Y chooses the start table: saved on the robot, from your code, or last time's if you forgot to save.

| Mode | When | How much |
|---|---|---|
| **FULL**, on the page "Make a new table" | You have no table yet | 4 places, 20 shots |
| **TRIM**, on the page "Fix the old table" | The table was good but the robot started missing | 2 places, 12 shots, the whole table moves |

Gamepad 1, PlayStation names in brackets:

| Button | Action |
|---|---|
| LB (L1) | flywheel on or off |
| RT (R2) | shoot, when the screen says READY |
| A (✕) | it scored |
| D-pad down / up | too short / too long |
| B (○) | undo the last answer |
| D-pad left / right | change the distance, only before the first answer at this place |
| RB (R1) | next place; after the last one it returns to places you skipped |
| X (□) | hold: the robot drives to the place, if you set that up |
| Y (△) | save the table on the robot |

1. Press START and put the robot on the place shown on the map, shooter to the HIVE. Want another place? Press on the map before the first answer. If the robot does not fit at the distance, the program takes the farthest place that fits.
2. Press LB and wait for READY. Hold RT until **one** ball leaves, then let go.
3. Answer and shoot again. The rpm will jump and some balls will miss: that is how the program finds the limits. The best number so far is `Best rpm here`.
4. When the screen says DONE, press RB and move.
5. Press Y at the end and copy the `new ShotTable(...)` line into your code.

### What to answer

| What happened | Answer |
|---|---|
| Fell early, hit the near or lower edge | short |
| Flew over, hit the far or upper edge | long |
| Went in and bounced out | by the wall it bounced off: far is "long", near is "short" |
| Went sideways, or you are not sure | nothing, shoot again |
| Several balls flew | only about the first: the others fly at a lower rpm |

## In your match code

The same for TeleOp and autonomous:

```java
import org.firstinspires.ftc.teamcode.shottuner.*;

static final ShotTable MY_TABLE = new ShotTable(...);           // the line you copied

ShotTable table = ShotTunerOpMode.saved("shooter", MY_TABLE);   // once, in init
double rpm = table.rpm(distance);                               // every loop
flywheel.setVelocity(rpm * TICKS_PER_REV / 60);
```

**The file on the robot wins over the code.** While it exists, new numbers in `MY_TABLE` and `startTable()` do nothing. To use them, start the program, press Y before START until it says "from the code", and after START press Y to save.

## If it does not work

- **The flywheel stops by itself.** No speed is measured: check the encoder cable and the motor direction.
- **No READY.** The flywheel does not reach the target. Check the encoder ticks, the gear ratio, the top speed and the motor's PIDF.
- **The same rpm sometimes scores and sometimes misses.** A table cannot fix that, look at the mechanism.
- **Balls go sideways.** That is aiming, not rpm.
- **Hood angle** is not tuned.

## Does it help?

Simulation only, not measured on real robots yet. 80 virtual robots, 5% wrong answers. 100% is the best possible table.

| | Shot Tuner | Careful tuning by hand |
|---|---|---|
| New table from one guess about 10% off, 20 shots | 93% | 90% |
| Same, but the guess is 30% off | 92% | 81% |
| Table off by about 5%, the same everywhere, 12 shots | 97% | 98% |
| Table off by about 5%, differently near and far, 12 shots | 96% | 95% |

So a careful person who never presses the wrong button gets about the same by hand. Shot Tuner helps when you have no method yet, little time, or a bad first guess.

Table still scoring well? Leave it. TRIM makes a good table about 1 point worse on average, and FULL can spoil it.

## Try it without a robot

`sh shot-tuner/test/run.sh Demo` starts a pretend robot and prints the page address; `Demo hand` is a robot that is moved by hand, `Demo none` one without localization. `Stand` is a robot with motors for the whole way with no code. Without a word after it, it runs the tests. Needs JDK 17 or newer; on Windows use Git Bash.
