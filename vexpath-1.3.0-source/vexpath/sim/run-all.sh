#!/usr/bin/env bash
# Runs every check that does NOT need Minecraft. Needs a JDK 21 (javac).
set -euo pipefail
cd "$(dirname "$0")/.."
JAVAC="${JAVAC:-javac}"; JAVA="${JAVA:-java}"
OUT=$(mktemp -d)

echo "== 1/4  compile pure-Java core (-Xlint:all) =="
$JAVAC -Xlint:all -d "$OUT/core" src/main/java/vexpath/core/*.java

echo "== 2/4  property checks =="
$JAVAC -cp "$OUT/core" -d "$OUT/sim" sim/Sim.java sim/Checks.java sim/Arrival.java
$JAVA -cp "$OUT/core:$OUT/sim" Checks

echo "== 3/4  route-diversity simulation (baseline vs VexPath) =="
$JAVA -cp "$OUT/core:$OUT/sim" Sim "${1:-300}"

echo "== 3b  open-field arrival spread (pile / column) =="
$JAVA -cp "$OUT/core:$OUT/sim" Arrival 200

echo "== 4/4  RouteAdapter against a fake VexNav field (API stubs, NOT real Minecraft) =="
find sim/adapter/stubs -name '*.java' | grep -vE 'core/Vec3i|core/BlockPos|world/entity/Entity.java|slf4j/LoggerFactory' > "$OUT/a.txt"
find sim/adapter/stubs-override -name '*.java' >> "$OUT/a.txt"
find src/main/java -name '*.java' | grep -v 'mixin/VexNavStatics' >> "$OUT/a.txt"
$JAVAC -proc:none -d "$OUT/adapter" @"$OUT/a.txt" sim/adapter/AdapterTest.java
$JAVA -cp "$OUT/adapter" AdapterTest
