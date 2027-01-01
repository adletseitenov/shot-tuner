# Shot Tuner: shooter table tuning for FTC

Helps you build the table "distance → flywheel rpm". You shoot and press "scored", "short" or "long", and it tells you which rpm to try next.

Made by FTC team 24690 Tailwind. [На русском](README.ru.md)

> **Status: beta.** Checked on a PC and in simulation. Real-robot testing is still under way, so try it at practice first.

## Two modes

| Mode | When | How much |
|---|---|---|
| **TRIM** | The table was good but the robot started missing: a repair, another battery, worn balls | 1 place, 5 shots |
| **FULL** | You have no table yet | 4 places, 20 shots |

## Install in Android Studio

1. Unzip into the root of your FtcRobotController project. It adds `TeamCode/src/main/java/org/firstinspires/ftc/teamcode/shottuner`.
2. Open `SimpleShotTuner.java` and enter your motor names and the encoder ticks per turn of the **flywheel**.
3. Get a start table from the [simulator](https://tailwind-hive-shot.vercel.app): press "Copy the table for Shot Tuner" near the bottom and paste the line into `startTable()`.
4. Load the code and run **Shot Tuner**.

If your feeding is more than one motor (a gate, your own controller), see `examples/TailwindShotTuner.java`.

## How to use it

Gamepad 1, PlayStation names in brackets:

| Button | Action |
|---|---|
| X (□) before START | choose TRIM or FULL |
| LB (L1) | flywheel on or off |
| RT (R2) | shoot, only when the screen says READY |
| A (✕) | it scored |
| D-pad down / up | too short / too long |
| B (○) | undo the last answer |
| D-pad left / right | distance, if the robot does not know it |
| RB (R1) | next place |
| Y (△) | save the table on the robot |

1. Put the robot at the distance on the screen. Cannot stand exactly there? Enter yours before the first shot.
2. Shoot one ball at a time and answer after each.
3. After 5 shots press RB and move. TRIM has only one place.
4. Press Y at the end, and copy the line from the screen into your code, so the table survives a new hub.

Ball went sideways? Press nothing. That is aiming, not rpm.

**Always measure distance the same way**, exactly as your match code does.

## In your match code

```java
ShotTable table = ShotTunerOpMode.saved("shooter", MY_TABLE);   // once, in init
double rpm = table.rpm(distance);                               // every loop
```

`MY_TABLE` is the line you copied from the screen. It is used when the robot has no saved file.

## Does it help?

Simulation with 40 virtual robots. 100% is the best possible table; in 5% of answers the wrong button was pressed.

| | Shot Tuner | Best method by hand | Just ±100 rpm |
|---|---|---|---|
| New table from a single guess, 20 shots | 92% | 89% | 85% |
| Table off by about 5%, 5 shots | 95% | 92% | 91% |

If you carefully look for "short" and "long" and never press the wrong button, you get nearly the same by hand. Shot Tuner is there so you do not have to think about it or worry about mistakes.

## What it cannot fix

- A flywheel that does not hold its speed. Tune its controller first.
- A shooter that shoots differently every time.
- Aiming left or right.
- Hood angle: only rpm is tuned.

## Safety

The flywheel spins only after START and LB. Set your shooter's limit in `maxRpm()`, wear safety glasses, keep hands away.

## Tests

`test/run.sh` runs the tests without a robot or the FTC SDK. Needs JDK 17 or newer.
