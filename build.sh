#!/bin/bash
set -eu
bash prepare.sh
B=${BUILD_TOOLS:-../android-15}
A=${ANDROID_JAR:-../android-35/android.jar}
E=${ECJ:-../ecj.jar}
: "${KEYSTORE:?supply an Android signing keystore}" "${KS_PASS:?supply keystore password}"
mkdir -p out/classes
find out/classes -name "*.class" -delete
"$B/aapt" package -f -M AndroidManifest.xml -I "$A" -A assets -S res -F out/base.apk
java -jar "$E" -proc:none -warn:none -encoding UTF-8 -1.8 -classpath "$A" -d out/classes src/*.java
"$B/d8" --lib "$A" --min-api 29 --output out out/classes/com/ayman/voltrahome/*.class
(cd out && zip -q base.apk classes.dex)
"$B/zipalign" -f 4 out/base.apk out/aligned.apk
"$B/apksigner" sign --ks "$KEYSTORE" --ks-pass env:KS_PASS --out VoltraHome-1.3.apk out/aligned.apk
"$B/apksigner" verify --verbose VoltraHome-1.3.apk
