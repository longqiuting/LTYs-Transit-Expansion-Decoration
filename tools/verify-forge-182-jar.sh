#!/usr/bin/env bash
# 校验 lted-forge-1.18.2 jar：类集 vs Fabric 1.18.2 / 资源数 / reobf 是否已落到 m_xxxxx_
set -uo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2
J="forge-v1.18.2/build/libs/lted-forge-1.18.2-3.0.0.jar"
F="v1.18.2/build/libs/LTYs-Transit-Expansion-Decoration-1.18.2-3.0.0.jar"
JAR="C:/Program Files/Java/jdk-17/bin/jar"
JAVAP="C:/Program Files/Java/jdk-17/bin/javap"
ls -l "$J"
echo "entries : $("$JAR" tf "$J" | wc -l)"
echo "classes : $("$JAR" tf "$J" | grep -c '\.class$')"
echo "assets  : $("$JAR" tf "$J" | grep -c '^assets/')   (fabric: $("$JAR" tf "$F" | grep -c '^assets/'))"
echo "data    : $("$JAR" tf "$J" | grep -c '^data/')     (fabric: $("$JAR" tf "$F" | grep -c '^data/'))"
echo "net.fabricmc 引用: $("$JAR" tf "$J" | grep -c 'net/fabricmc')  (must be 0)"

echo "--- 类集（dev/js 下，排除 forge 平台层）---"
"$JAR" tf "$J" | grep '^dev/js/mtrheadlight/.*\.class$' | grep -v '^dev/js/mtrheadlight/forge/' | sort > /tmp/lted-forge-182.txt
"$JAR" tf "$F" | grep '^dev/js/mtrheadlight/.*\.class$' | sort > /tmp/lted-fabric-182.txt
echo "fabric: $(wc -l < /tmp/lted-fabric-182.txt)  forge: $(wc -l < /tmp/lted-forge-182.txt)"
echo "fabric 有、forge 无：$(comm -23 /tmp/lted-fabric-182.txt /tmp/lted-forge-182.txt | wc -l)"
echo "forge 有、fabric 无：$(comm -13 /tmp/lted-fabric-182.txt /tmp/lted-forge-182.txt | wc -l)"

echo "--- reobf check (SRG members expected) ---"
"$JAVAP" -p -classpath "$J" dev.js.mtrheadlight.clock.ClockBlock | grep -E "m_[0-9]+_" | head -4
"$JAVAP" -p -classpath "$J" 'dev.js.mtrheadlight.xiamen.XiamenPsdBlocks$Door' | grep -E "m_[0-9]+_" | head -4
