#!/bin/sh
# Тесты HUD без запуска игры. Из корня suite сначала:
#   ./gradlew -Ptarget=<цели> hud printClasspath
# LogicTest идёт всегда, GameTest — для каждой собранной Fabric-цели, widths.py — если передан jar игры
# (нужен Pillow):  hud/test/run.sh [client.jar]
test=$(cd "$(dirname "$0")" && pwd)
suite=$(cd "$test/../.." && pwd)
jdk=${JAVA_HOME:-/opt/jdks/jdk25}
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
out=$(mktemp -d) || exit 1
trap 'rm -rf "$out"' EXIT
status=0

"$jdk/bin/javac" --release 17 -encoding UTF-8 -d "$out/logic" \
    "$suite"/hud/src/java/studio/hvoya/hud/logic/*.java "$test/LogicTest.java" \
    && "$jdk/bin/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$out/logic" LogicTest || status=1

ran=0
for list in "$suite"/build/classpath/1.*-fabric.txt; do
    t=$(basename "$list" .txt)
    classes=$suite/build/targets/$t/build/classes/java/hud
    [ -d "$classes" ] || continue
    ran=$((ran + 1))
    cp=$classes:$(paste -sd: "$list")
    mkdir -p "$out/$t"
    if "$jdk/bin/javac" -proc:none -nowarn -encoding UTF-8 -cp "$cp" -d "$out/$t" "$test/GameTest.java" \
        && (cd "$out/$t" && "$jdk/bin/java" -cp "$cp:." GameTest > log 2>&1); then
        echo "GameTest $t: $(grep -o 'OK [0-9]*' "$out/$t/log")"
    else
        echo "GameTest $t: ОШИБКА"; grep -E 'Error|Exception|^\s+at ' "$out/$t/log" | head -8; status=1
    fi
done
[ $ran -gt 0 ] || { echo "GameTest пропущен: нет собранных Fabric-целей"; status=1; }

if [ -n "$1" ]; then python3 "$test/widths.py" "$1" || status=1; fi
exit $status
