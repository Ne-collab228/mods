#!/bin/bash
cd /tmp/claude-0/s/987388362353/scratchpad/finder-test
LIBS=$(find /root/.gradle/caches/modules-2 -name '*.jar' | grep -E '/(joml|sponge-mixin|gson|brigadier|datafixerupper|guava|fastutil|authlib|jspecify|slf4j-api|jsr305|annotations|netty-buffer|lwjgl-glfw|lwjgl|fabric-loader|mergedtool|forge)/' | grep -v sources | tr '\n' ':')
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
build(){ rm -rf gen-$1 cls-$1; python3 -I pre.py /home/user/mods/suite/finder/src/java gen-$1 $1 $4 || return; echo "== $1 $4"; $3 -nowarn -proc:none -encoding utf-8 -d cls-$1 -cp "$2:$LIBS" $(find gen-$1 stubs -name '*.java') 2>&1 | grep -v 'unknown enum\|EnvType\|warning'; }
build 1.20.1 /home/user/mods/suite/build/targets/1.20.1-forge/build/moddev/artifacts/forge-1.20.1-47.1.106-merged.jar javac forge
build 1.21.1 /root/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged/1.21.1-loom.mappings.1_21_1.layered+hash.1992839665-v2/minecraft-merged-1.21.1-loom.mappings.1_21_1.layered+hash.1992839665-v2.jar javac fabric
build 26.1.2 $(grep -E "minecraft-merged|client" /home/user/mods/suite/build/classpath/26.1.2-fabric.txt | tr "\n" ":") /opt/jdks/jdk25/bin/javac fabric
build 26.4.1 /root/.gradle/caches/fabric-loom/minecraftMaven/net/minecraft/minecraft-merged-deobf/26.4.1/minecraft-merged-deobf-26.4.1.jar /opt/jdks/jdk25/bin/javac fabric
