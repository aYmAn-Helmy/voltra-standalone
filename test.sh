#!/bin/bash
set -eu
bash prepare.sh
java -jar "${ECJ:-../ecj.jar}" -proc:none -warn:none -encoding UTF-8 -1.8 -d out/test src/Wire.java tests/ProtocolTest.java
timeout 25 java -cp out/test com.ayman.voltrahome.ProtocolTest
