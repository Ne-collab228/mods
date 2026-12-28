#!/bin/bash
# Проверки Finder без запуска игры. Запуск откуда угодно: suite/finder/test/run.sh [цели...]
#   всегда: логика мода (LogicTest);
#   для каждой цели Fabric: перевод стопок игры в записи памяти (GameTest) на настоящих классах игры.
# Пути к JDK: переменные JDK17 и JDK25. Перед GameTest цель собирается Gradle. Подписи: widths.py.
set -eu
here=$(cd "$(dirname "$0")" && pwd)
suite=$(cd "$here/../.." && pwd)
jdk17=${JDK17:-/opt/jdks/jdk17}
jdk25=${JDK25:-/opt/jdks/jdk25}
targets=("$@")
[ ${#targets[@]} -gt 0 ] || targets=(1.20.1-fabric 1.20.4-fabric 1.21.1-fabric 1.21.11-fabric 26.4.1-fabric)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

gson=$(find "${GRADLE_USER_HOME:-$HOME/.gradle}/caches" -name 'gson-2*.jar' ! -name '*sources*' | sort | head -1)
"$jdk17/bin/javac" --release 17 -encoding UTF-8 -nowarn -cp "$gson" -d "$work/logic" \
    "$suite"/finder/src/java/studio/hvoya/finder/logic/*.java "$here/LogicTest.java"
(cd "$work" && "$jdk17/bin/java" -Dfile.encoding=UTF-8 -cp "logic:$gson" LogicTest 2>log) || { cat "$work/log"; exit 1; }

for t in "${targets[@]}"; do
    echo "== $t"
    (cd "$suite" && JAVA_HOME="$jdk25" flock /tmp/hvoya-gradle.lock ./gradlew -q -Ptarget="$t" finder printClasspath >"$work/gradle" 2>&1) \
        || { tail -30 "$work/gradle"; exit 1; }
    cp="$suite/build/targets/$t/build/classes/java/finder:$(paste -sd: "$suite/build/classpath/$t.txt")"
    mc=${t%-*}
    case $mc in
        1.20.1|1.20.4) source=GameTestNbt ;;
        *) source=GameTestComponents ;;
    esac
    "$jdk25/bin/javac" -proc:none -nowarn -encoding UTF-8 -cp "$cp" -d "$work/$t" "$here/$source.java" "$here/GameCheck.java"
    (cd "$work" && "$jdk25/bin/java" -Dfile.encoding=UTF-8 -cp "$t:$cp" $source >log 2>&1) || { tail -30 "$work/log"; exit 1; }
    grep -o 'OK, checks: [0-9]*' "$work/log"
done
