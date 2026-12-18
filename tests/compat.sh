#!/bin/bash
set -eu
F=${FIRMWARE_SRC:-../mttl_w01_standalone-main/source/standalone/firmware}
J=${JSON_JAR:-../json.jar}
mkdir -p out/test
java -jar "${ECJ:-../ecj.jar}" -classpath "$J" -proc:none -warn:none -encoding UTF-8 -1.8 -d out/test src/Settings.java tests/SettingsTest.java
java -cp "out/test:$J" com.ayman.voltrahome.SettingsTest
gcc -I"$F" tests/firmware.c "$F/settings.c" "$F/protection.c" "$F/scheduler.c" -o out/compat
out/compat < out/config.bin
