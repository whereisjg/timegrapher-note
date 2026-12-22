#!/bin/sh
# engine.sh out.jar [commit]   the app's engine (engine/Tg.kt as it is now, or as of a commit) as a jar for synth.js, speed.js and parity.js
set -e
case "$1" in /*) O=$1;; "") echo "engine.sh out.jar [commit]"; exit 1;; *) O=$PWD/$1;; esac
cd "$(dirname "$0")/../.."; B=$HOME/.cache/watchnote-bench; K=2.1.21; mkdir -p "$B"
for j in kotlin/kotlin-compiler-embeddable/$K kotlin/kotlin-stdlib/$K kotlin/kotlin-script-runtime/$K kotlin/kotlin-daemon-embeddable/$K kotlin/kotlin-reflect/1.6.10 \
  kotlinx/kotlinx-coroutines-core-jvm/1.8.0 intellij/deps/trove4j/1.0.20200330 annotations/13.0; do
  f=$(basename "$(dirname $j)")-$(basename $j).jar; [ -s "$B/$f" ] || { curl -fsSL --retry 6 -A Mozilla/5.0 -o "$B/$f.part" https://repo.maven.apache.org/maven2/org/jetbrains/$j/$f; mv "$B/$f.part" "$B/$f"; }
done
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; S=app/src/main/java/app/tgnote/timegrapher/engine/Tg.kt
if [ -n "$2" ]; then git show "$2:$S" > "$T/Tg.kt"; else cp $S "$T/"; fi
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
java -Xmx2g -cp "$B/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -nowarn -jvm-target 17 -cp "$B/kotlin-stdlib-$K.jar" -d "$O" "$T/Tg.kt" tools/bench/EngineServer.kt
