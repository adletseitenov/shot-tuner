#!/bin/sh
# ./run.sh = tests, ./run.sh Demo = a pretend robot for the web page. No robot and no FTC SDK needed.
# Needs a JDK, 17 or newer; set JAVA_HOME if java is not on the path.
set -e
cd "$(dirname "$0")"
B="${JAVA_HOME:+$JAVA_HOME/bin/}"; O=$(mktemp -d)
find fake ../../TeamCode/src/main/java/org/firstinspires/ftc/teamcode/shottuner -name "*.java" > "$O/list"; printf "ShotTunerTest.java\nDemo.java\n" >> "$O/list"
sed 's/.*/"&"/' "$O/list" > "$O/quoted"
"${B}javac" --release 8 -Xlint:-options -d "$O" @"$O/quoted"
"${B}java" -cp "$O" "${1:-ShotTunerTest}"
