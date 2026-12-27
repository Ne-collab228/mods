#!/bin/sh
# Показывает методы и поля класса игры в нужной версии:
#   tools/api.sh 1.21.8-fabric net.minecraft.client.gui.GuiGraphics [слово для поиска]
# Сначала один раз: ./gradlew -Ptarget=1.21.8-fabric printClasspath
cd "$(dirname "$0")/.." || exit 1
list=build/classpath/$1.txt
[ -f "$list" ] || { echo "нет $list: запустите printClasspath"; exit 1; }
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
"${JAVA_HOME:-/opt/jdks/jdk25}/bin/javap" -p -cp "$(paste -sd: "$list")" "$2" | grep -iE "${3:-.}"
