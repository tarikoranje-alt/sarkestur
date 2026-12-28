#!/bin/bash
# Sarkestur masaustu: tek parca Sarkestur.jar uretir (java -jar ile calisir).
set -e
cd "$(dirname "$0")"
rm -rf build && mkdir -p build/classes build/fat
CORE=../app/src/main/java/com/tarik/dinle/core
CP=$(ls lib/*.jar | tr '\n' ':')
JDK=${JDK:-$HOME/.local/opt/jdk-21.0.13+9}
"$JDK/bin/javac" --release 17 -encoding UTF-8 -nowarn -d build/classes -cp "$CP" $CORE/*.java src/com/tarik/sarkestur/*.java
cd build/fat
for j in ../../lib/*.jar; do unzip -qqo "$j" -x 'META-INF/*.SF' 'META-INF/*.RSA' 'META-INF/*.DSA' 'META-INF/MANIFEST.MF' 'module-info.class' 'META-INF/versions/*/module-info.class' 2>/dev/null || true; done
cp -r ../classes/* .
mkdir -p web && cp -r ../../web/* web/
printf 'Main-Class: com.tarik.sarkestur.Server\nMulti-Release: true\n' > ../manifest.txt
"$JDK/bin/jar" cfm ../Sarkestur.jar ../manifest.txt .
cd ../..
ls -la build/Sarkestur.jar
