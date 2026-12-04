#!/usr/bin/env bash
# 对比 Fabric 1.19.2 jar 与 Forge 1.19.2 jar 的 dev/js/mtrheadlight 类集合
set -uo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 2
JAR="C:/Program Files/Java/jdk-17/bin/jar"
F="v1.19.2/build/libs/LTYs-Transit-Expansion-Decoration-1.19.2-3.0.0.jar"
G="forge-v1.19.2/build/libs/lted-forge-1.19.2-3.0.0.jar"
"$JAR" tf "$F" | grep '^dev/js/mtrheadlight/.*\.class$' | grep -v '/forge/' | sort > /tmp/f192.txt
"$JAR" tf "$G" | grep '^dev/js/mtrheadlight/.*\.class$' | grep -v '/forge/' | sort > /tmp/g192.txt
echo "fabric classes: $(wc -l < /tmp/f192.txt)"
echo "forge  classes: $(wc -l < /tmp/g192.txt)"
echo "--- 只在 Fabric 里（应为空） ---"; comm -23 /tmp/f192.txt /tmp/g192.txt
echo "--- 只在 Forge 里（MixinPlugin/额外桥接正常） ---"; comm -13 /tmp/f192.txt /tmp/g192.txt
