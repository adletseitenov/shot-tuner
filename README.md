# Shot Tuner

FTC shooter tuning. You shoot and press "scored", "short" or "long"; the program tells you which rpm to try next and builds the table "distance → flywheel rpm".

![The page the robot opens on your laptop or phone](shot-tuner/page/page.png)

**[Guide in English](shot-tuner/README.md)** · **[Инструкция на русском](shot-tuner/README.ru.md)** · [Download zip](https://github.com/adletseitenov/shot-tuner/releases/latest/download/shot-tuner.zip) · [Shot simulator: start table and best angle](https://tailwind-hive-shot.vercel.app)

- **No code:** open the robot's page on a laptop, choose your motors, press Start. The page checks the motors, spins the flywheel, shoots, and has a STOP button.
- New table: 4 places, 20 shots. Table that went off: 2 places, 12 shots.
- A field map shows which tile to put the robot on. With localization (Pedro Pathing or any other) you see the robot move, and it can drive to the place while you hold a button.
- Everything works from the gamepad too. The page has its own port and does not touch FTC Dashboard, Panels or Limelight.
- Plain Java, no libraries. Every change is built against the FTC SDK 11.0 and 12.0.

**Beta:** checked in simulation, not yet on a real robot. Tried it? Please tell us in Issues how it went.

Made by FTC team 24690 Tailwind. MIT license.
