#!/bin/sh
# Проверки без игры: берут только классы, которые про игру не знают. Запуск: sh test/run.sh
# keys.txt — ключи названий лодок и вагонетки с сундуком из en_us.json каждой версии игры.
cd "$(dirname "$0")/.." || exit 1
export PATH="${JAVA_HOME:-/opt/jdks/jdk25}/bin:$PATH"
out=$(mktemp -d)
javac -encoding UTF-8 -d "$out" src/java/studio/hvoya/sorter/plan/*.java test/*.java || exit 1
status=0
for name in GateTest PlanTest DepositTest LagTest V2; do
    java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$out" "$name" test/keys.txt || status=1
done
rm -rf "$out"
exit $status
