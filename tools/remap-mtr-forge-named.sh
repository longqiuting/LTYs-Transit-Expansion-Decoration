#!/usr/bin/env bash
# tools/remap-mtr-forge-named.sh — 判定 MTR 的 *Forge* 产物能不能直接 compileOnly / extends。
#
# 背景：Fabric 侧的 MTR 产物是 intermediary 命名（net.minecraft.class_2248），必须先重映射成
# named 才能在源码里继承（见 tools/remap-mtr-named.sh）。Forge 侧不同，有三种可能：
#
#   A. intermediary（Fabric 包的 Forge 端）：需要重映射 → 直接转交 remap-mtr-named.sh。
#   B. SRG 成员名 + official 类名：这是 Forge 发布物的**正常生产命名**（1.17+ 的 reobf 结果）。
#      可以直接 extends 并 @Override（写 official 方法名）。reobf 后我们的覆写与 MTR 里的
#      m_xxxxx_ 落到同一个名字上，运行期是真覆写。1.19.4-3.2.2-hotfix-1 属于这一类。
#   C. 全 official（少见）：直接用。
#
# 判定方式：javap 一个 MTR 方块类，看它继承来的 MC 方法/类型长什么样。
#
# 用法：tools/remap-mtr-forge-named.sh [mcver] [--jar <in.jar>] [--out <out.jar>]
#   mcver 默认 1.19.4
# 退出码：0 = jar 可直接用；2 = 需要人工处理（stderr 说明原因）。
set -euo pipefail

mp() {
  if command -v cygpath >/dev/null 2>&1; then cygpath -m "$1"
  else printf '%s' "$1" | sed -E 's#^/([A-Za-z])/#\1:/#'; fi
}

ROOT="$(mp "$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)")"
MCVER="1.19.4"
JAR=""
OUT=""

while [ $# -gt 0 ]; do
  case "$1" in
    --jar) JAR="$2"; shift 2 ;;
    --out) OUT="$2"; shift 2 ;;
    -h|--help) sed -n '2,/^set -euo/p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; exit 0 ;;
    -*) echo "unknown option $1" >&2; exit 1 ;;
    *) MCVER="$1"; shift ;;
  esac
done

JAR="${JAR:-$ROOT/libs/MTR-forge-$MCVER-3.2.2-hotfix-1.jar}"
OUT="${OUT:-${JAR%.jar}-named.jar}"
[ -f "$JAR" ] || { echo "missing input jar: $JAR" >&2; exit 2; }

JAVAP="${JAVA_HOME:+$JAVA_HOME/bin/}javap"
command -v "$JAVAP" >/dev/null 2>&1 || JAVAP="C:/Program Files/Java/jdk-17/bin/javap.exe"

CLASS="mtr.block.BlockPSDAPGDoorBase"
unzip -Z1 "$JAR" | tr -d '\r' | grep -x 'mtr/block/BlockPSDAPGDoorBase.class' >/dev/null || {
  echo "no $CLASS in $JAR — not an MTR forge jar?" >&2; exit 2; }

SIG="$("$JAVAP" -p -classpath "$JAR" "$CLASS" 2>/dev/null)"

NS="official"
if printf '%s' "$SIG" | grep -qE 'net\.minecraft\.class_[0-9]+'; then
  NS="intermediary"
elif printf '%s' "$SIG" | grep -qE '\b[mf]_[0-9]+_'; then
  NS="srg-members"
fi

echo "[remap-mtr-forge] $MCVER  $CLASS  -> $NS"

case "$NS" in
  official)
    echo "[remap-mtr-forge] 全 official 命名，直接 compileOnly 即可。"
    exit 0 ;;
  srg-members)
    echo "[remap-mtr-forge] 类名 official + 继承方法 SRG（m_xxxxx_）——Forge 发布物的正常生产命名。"
    echo "[remap-mtr-forge] 可直接 extends / compileOnly（1.20.1 的 forge/ 也是这样用的）："
    echo "  · 源码里写 official 方法名并 @Override（如 getCollisionShape），编译过；"
    echo "  · reobf 后本模组的覆写同样变成 m_5939_，运行期与 MTR 的覆写是同一个方法。"
    [ -n "$OUT" ] && echo "[remap-mtr-forge] （无需产出 $OUT）"
    exit 0 ;;
  intermediary)
    echo "[remap-mtr-forge] intermediary 命名，转交 tools/remap-mtr-named.sh -> $OUT"
    exec "$ROOT/tools/remap-mtr-named.sh" "$JAR" "$OUT" "$MCVER" ;;
  *)
    echo "unknown namespace" >&2; exit 2 ;;
esac
