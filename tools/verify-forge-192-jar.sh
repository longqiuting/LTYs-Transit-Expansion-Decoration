#!/usr/bin/env bash
# 校验 lted-forge-1.19.2 jar：类数 / 资源数 / reobf 是否已落到 m_xxxxx_
set -uo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2
J="forge-v1.19.2/build/libs/lted-forge-1.19.2-3.0.0.jar"
JAR="C:/Program Files/Java/jdk-17/bin/jar"
JAVAP="C:/Program Files/Java/jdk-17/bin/javap"
ls -l "$J"
echo "entries : $("$JAR" tf "$J" | wc -l)"
echo "classes : $("$JAR" tf "$J" | grep -c '\.class$')"
echo "assets  : $("$JAR" tf "$J" | grep -c '^assets/')"
echo "data    : $("$JAR" tf "$J" | grep -c '^data/')"
echo "fabric  : $("$JAR" tf "$J" | grep -c 'net/fabricmc')  (must be 0; compat/FabricItemGroup 只是类名)"
echo "--- reobf check (SRG members expected) ---"
"$JAVAP" -p -classpath "$J" dev.js.mtrheadlight.clock.ClockBlock | grep -E "m_[0-9]+_" | head -4
"$JAVAP" -p -classpath "$J" 'dev.js.mtrheadlight.xiamen.XiamenPsdBlocks$Door' | grep -E "m_[0-9]+_" | head -4
