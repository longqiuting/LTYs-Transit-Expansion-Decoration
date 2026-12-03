#!/usr/bin/env bash
# forge-v1.19.2 的「编译 → 机械修复」循环（幂等，可重跑）。
#
#   tools/fix-java-gen.js          —— 表格修复 + 结构性修复（重复局部变量改名等）
#   tools/fix-java-gen-platform.js —— Fabric API → Forge 平台 shim（1.20.1 那套表格）
#   tools/fix-java-gen-192.js      —— 1.19.2 独有：compat 页签 API（builder/displayName、
#                                    ItemGroupEvents 立即注册）→ Reg.tab / Reg.tabEntries
#
# 用法：./tools/fix-java-gen-192.sh [--rounds N]
set -uo pipefail
R="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
if command -v cygpath >/dev/null 2>&1; then R="$(cygpath -m "$R")"; fi
GEN="$R/forge-v1.19.2/src/main/java-gen"
LOG="$R/.remap-work-192/javac.log"
JAVA_HOME_WIN="C:/Program Files/Java/jdk-17"
ROUNDS=6
[ "${1:-}" = "--rounds" ] && ROUNDS="${2:-6}"

cd "$R" || exit 2
mkdir -p "$(dirname "$LOG")"
export JAVA_GEN="$GEN"
export JAVAC_LOG="$LOG"

for round in $(seq 1 "$ROUNDS"); do
  echo "== 第 $round 轮编译"
  JAVA_HOME="$JAVA_HOME_WIN" ./forge-v1.19.2/gradlew -p forge-v1.19.2 compileJava \
    --offline --console=plain > "$LOG.raw" 2>&1
  iconv -f GBK -t UTF-8//TRANSLIT "$LOG.raw" > "$LOG" 2>/dev/null || cp "$LOG.raw" "$LOG"
  total=$(grep -c "错误: " "$LOG" 2>/dev/null || true)
  echo "   错误: $total"
  [ "$total" -eq 0 ] && { echo "== 编译通过"; exit 0; }
  dups=$(grep -c "中定义了变量" "$LOG" 2>/dev/null || true)
  [ "$dups" -eq 0 ] && { echo "== 没有可机械修复的重复变量，剩 $total 条需人工/表格处理"; exit 1; }

  echo "== 机械修复（重复变量 $dups 处）"
  node tools/fix-java-gen.js | tail -3
  node tools/fix-java-gen-platform.js | tail -2
  node tools/fix-java-gen-192.js | tail -2
done
exit 1
