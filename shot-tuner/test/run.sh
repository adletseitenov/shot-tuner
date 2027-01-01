#!/bin/sh
# ./run.sh = tests, ./run.sh Demo = a pretend robot for the web page (Demo hand, Demo none: it cannot drive, it does not know its place). No robot and no FTC SDK needed.
# Needs a JDK, 17 or newer; set JAVA_HOME if java is not on the path.
set -e
cd "$(dirname "$0")"
# SimpleShotTuner.java is left out: it holds your robot's code, and Android Studio checks it.
B="${JAVA_HOME:+$JAVA_HOME/bin/}"; O=$(mktemp -d)
find fake ../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/shottuner -name "*.java" ! -name SimpleShotTuner.java > "$O/list"; printf "ShotTunerTest.java\nBugs.java\nMapTest.java\nPageTest.java\nDemo.java\nStand.java\nEasyTest.java\n" >> "$O/list"
sed 's/.*/"&"/' "$O/list" > "$O/quoted"
"${B}javac" --release 8 -Xlint:-options -d "$O" @"$O/quoted"
if [ -n "$1" ]; then "${B}java" ${2:+-Drobot=$2} -cp "$O" "$1"; else for t in ShotTunerTest Bugs MapTest PageTest EasyTest; do "${B}java" -cp "$O" $t; done; fi
