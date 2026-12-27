#!/bin/sh
# $1 = цель, например 1.21.1-fabric
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
cd /tmp/claude-0/s/987388362353/scratchpad/hudtest
t=$1; mc=${t%-*}; l=${t##*-}
python3 pre.py $mc $l gen/$t
cp=$(paste -sd: /home/user/mods/suite/build/classpath/$t.txt)
rm -rf cls/$t; mkdir -p cls/$t
/opt/jdks/jdk25/bin/javac -proc:none --release $( [ $mc = 1.20.1 ] || [ $mc = 1.20.4 ] && echo 17 || echo 21 ) -encoding UTF-8 -Xlint:-options -nowarn -cp "$cp" -d cls/$t \
  $(find gen/$t -name '*.java') /home/user/mods/suite/core/src/stubs/com/terraformersmc/modmenu/api/*.java 2>&1 | tail -30
echo "== $t exit, classes: $(find cls/$t -name '*.class' | wc -l)"
