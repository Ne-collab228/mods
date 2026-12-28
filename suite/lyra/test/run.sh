#!/bin/sh
# Тесты чистых частей Lyra без игры: протокол, очередь, раскладка, время, текст и соединение
# с поддельной Lyra (test/fake_lyra.py). Нужны JDK, python3 и jar Gson (берётся из кэша игры или Gradle).
test=$(cd "$(dirname "$0")" && pwd)
jdk=${JAVA_HOME:-/opt/jdks/jdk25}
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
gson=${GSON_JAR:-$(find "${HVOYA_MC:-/opt/mc}/libraries/com/google/code/gson" "$HOME/.gradle/caches" \
    -name 'gson-*.jar' ! -name '*sources*' 2>/dev/null | sort -V | tail -1)}
[ -n "$gson" ] || { echo "нет jar Gson: задайте GSON_JAR"; exit 1; }
out=$(mktemp -d) || exit 1
trap 'rm -rf "$out"' EXIT
"$jdk/bin/javac" --release 17 -encoding UTF-8 -cp "$gson" -d "$out/classes" \
    "$test"/../src/java/studio/hvoya/lyra/logic/*.java "$test/LogicTest.java" || exit 1
"$jdk/bin/java" -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$out/classes:$gson" LogicTest "$test/fake_lyra.py" "$out"
