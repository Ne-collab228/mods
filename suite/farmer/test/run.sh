#!/bin/sh
# Проверки без игры: берут только классы, которые про игру не знают. Запуск: sh test/run.sh
cd "$(dirname "$0")/.." || exit 1
out=$(mktemp -d)
src=src/java/studio/hvoya/farmer
javac -encoding UTF-8 -d "$out" "$src"/Route.java "$src"/BlockGrid.java "$src"/Homing.java "$src"/Legs.java \
    "$src"/Doors.java "$src"/Attempts.java \
    "$src"/Targets.java "$src"/FloorCache.java "$src"/PointCheck.java "$src"/Follower.java test/studio/hvoya/farmer/*.java || exit 1
status=0
for name in GridTest ReturnTest ReviewTest FollowTest; do
    java -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -cp "$out" "studio.hvoya.farmer.$name" || status=1
done
rm -rf "$out"
exit $status
