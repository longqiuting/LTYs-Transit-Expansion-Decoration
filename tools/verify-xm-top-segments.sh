#!/usr/bin/env bash
# 校验「厦门屏蔽门吊板分段」在六个旧版模块（1.18.2/1.19.2/1.19.4 × Fabric/Forge）里与 1.20.1 基线一致。
#
# 三部分：
#   1. SegmentPlanner 真值表（真编译真运行，不 grep）：
#        门洞正上方 → STATION；floorMod(沿站台坐标, 8) < 4 → ROUTE；其余 → DIRECTION。
#   2. 各模块渲染器接线：STATION 走站名、ROUTE 走线路条带、DIRECTION 走 XiamenDirectionArrow。
#   3. 对应 MTR jar 的 RenderType 常量：
#        3.6.4.2（1.20.1 基线）有 STATION_NAME；3.2.2（三个旧版）只有 ARROW/ROUTE/NONE。
#        旧版因此用 ClientCache#getSingleRowStationName 自己铺站名段 —— 这里核对该方法存在。
set -uo pipefail
ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
mp() { cygpath -m "$1" 2>/dev/null || printf '%s' "$1"; }
ROOTM="$(mp "$ROOT")"
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVAP="${JAVA_HOME:+$JAVA_HOME/bin/}javap"
if ! command -v "$JAVAC" >/dev/null 2>&1; then
  JAVAC="C:/Program Files/Java/jdk-17/bin/javac.exe"
  JAVAP="C:/Program Files/Java/jdk-17/bin/javap.exe"
fi
FAIL=0
ok()   { printf '  ok   %s\n' "$1"; }
bad()  { printf '  FAIL %s\n' "$1"; FAIL=1; }

echo "== 1. SegmentPlanner 真值表 =="
TMP="$(mktemp -d)"
cat > "$TMP/SegCheck.java" <<'EOF'
import dev.js.mtrheadlight.xiamen.SegmentPlanner;
public final class SegCheck {
    private static int failures;
    private static void eq(String what, SegmentPlanner.Segment want, SegmentPlanner.Segment got) {
        if (want != got) { System.out.println("  FAIL " + what + " want=" + want + " got=" + got); failures++; }
        else { System.out.println("  ok   " + what + " = " + got); }
    }
    public static void main(String[] args) {
        // 门洞正上方：固定 STATION，不参与循环（x 取任何值都一样）
        eq("door x=0", SegmentPlanner.Segment.STATION, SegmentPlanner.forTop(0, 0, true, true));
        eq("door x=5", SegmentPlanner.Segment.STATION, SegmentPlanner.forTop(5, 0, true, true));
        eq("door z=5", SegmentPlanner.Segment.STATION, SegmentPlanner.forTop(0, 5, false, true));
        // 非门洞：floorMod(coord,8) < 4 → ROUTE；4..7 → DIRECTION
        eq("x=0", SegmentPlanner.Segment.ROUTE, SegmentPlanner.forTop(0, 0, true, false));
        eq("x=3", SegmentPlanner.Segment.ROUTE, SegmentPlanner.forTop(3, 0, true, false));
        eq("x=4", SegmentPlanner.Segment.DIRECTION, SegmentPlanner.forTop(4, 0, true, false));
        eq("x=7", SegmentPlanner.Segment.DIRECTION, SegmentPlanner.forTop(7, 0, true, false));
        eq("x=8", SegmentPlanner.Segment.ROUTE, SegmentPlanner.forTop(8, 0, true, false));
        eq("x=-1", SegmentPlanner.Segment.DIRECTION, SegmentPlanner.forTop(-1, 0, true, false));
        // 沿 z 轴（面朝东西）取 z
        eq("z=2", SegmentPlanner.Segment.ROUTE, SegmentPlanner.forTop(99, 2, false, false));
        eq("z=6", SegmentPlanner.Segment.DIRECTION, SegmentPlanner.forTop(99, 6, false, false));
        if (failures > 0) { System.out.println("  " + failures + " case(s) failed"); System.exit(1); }
    }
}
EOF
if "$JAVAC" -encoding UTF-8 -d "$(mp "$TMP")" "$ROOTM/common/src/main/java/dev/js/mtrheadlight/xiamen/SegmentPlanner.java" "$(mp "$TMP")/SegCheck.java" 2>&1 | sed 's/^/    /' && java -cp "$(mp "$TMP")" SegCheck; then ok "SegmentPlanner 分段真值表"; else bad "SegmentPlanner 分段真值表"; fi

echo "== 2. 各模块渲染器接线 =="
check_renderer() {
  local label="$1" f="$2"
  [ -f "$f" ] || { bad "$label 缺文件 $f"; return; }
  grep -q "SegmentPlanner.forTop" "$f" || bad "$label 没有 SegmentPlanner.forTop"
  grep -q "case STATION" "$f" && grep -q "stationName(platformId, aspect)" "$f" \
    && ok "$label STATION → 站名贴图" || bad "$label STATION 分支缺失"
  grep -q "case DIRECTION" "$f" && grep -q "xiamenDirectionArrow(platformId, arrowDirection, aspect, true)" "$f" \
    && ok "$label DIRECTION → XiamenDirectionArrow" || bad "$label DIRECTION 分支缺失"
  grep -q "topPanel(platformId" "$f" && ok "$label ROUTE → 线路条带" || bad "$label ROUTE 分支缺失"
  grep -q "RenderRouteBase.RenderType.NONE" "$f" && ok "$label 返回 NONE（自绘）" || bad "$label 未返回 NONE"
}
for v in v1.18.2 v1.19.2 v1.19.4; do
  check_renderer "Fabric $v" "$ROOT/$v/src/main/java/dev/js/mtrheadlight/xiamen/XiamenPsdTopRenderer.java"
done
for v in forge-v1.18.2 forge-v1.19.2 forge-v1.19.4; do
  check_renderer "Forge $v" "$ROOT/$v/src/main/java-gen/dev/js/mtrheadlight/xiamen/XiamenPsdTopRenderer.java"
done

echo "== 3. MTR jar：RenderType 常量与站名生成入口 =="
check_enum() {
  local label="$1" jar="$2" want_station="$3"
  [ -f "$jar" ] || { bad "$label 缺 jar $jar"; return; }
  local enum
  enum="$("$JAVAP" -classpath "$jar" 'mtr.render.RenderRouteBase$RenderType' 2>/dev/null)"
  for c in ARROW ROUTE NONE; do
    printf '%s\n' "$enum" | grep -q "RenderType $c;" && ok "$label RenderType.$c" || bad "$label 缺 RenderType.$c"
  done
  if [ "$want_station" = yes ]; then
    printf '%s\n' "$enum" | grep -q "RenderType STATION_NAME;" && ok "$label RenderType.STATION_NAME（基线可用）" || bad "$label 缺 RenderType.STATION_NAME"
  else
    if printf '%s\n' "$enum" | grep -q "RenderType STATION_NAME;"; then
      bad "$label 竟然有 STATION_NAME（预期 3.2.2 没有）"
    else
      ok "$label 无 STATION_NAME（3.2.2 事实）→ 站名段自绘"
    fi
    "$JAVAP" -classpath "$jar" mtr.client.ClientCache 2>/dev/null | grep -q "getSingleRowStationName(long, float)" \
      && ok "$label ClientCache#getSingleRowStationName 可用" || bad "$label 缺 getSingleRowStationName"
  fi
}
check_enum "MTR 1.20.1 3.6.4.2" "$ROOTM/libs/MTR-fabric-1.20.1-3.6.4.2-named.jar" yes
check_enum "MTR 1.18.2 3.2.2" "$ROOTM/libs/MTR-fabric-1.18.2-3.2.2-hotfix-1-named.jar" no
check_enum "MTR 1.19.2 3.2.2" "$ROOTM/libs/MTR-fabric-1.19.2-3.2.2-hotfix-1-named.jar" no
check_enum "MTR 1.19.4 3.2.2" "$ROOTM/libs/MTR-fabric-1.19.4-3.2.2-hotfix-1-named.jar" no

echo "== 4. 构建产物（存在则核对 class） =="
check_jar() {
  local label="$1" jar="$2"
  [ -f "$jar" ] || { echo "  skip $label（未构建）"; return; }
  "$JAVAP" -p -classpath "$jar" dev.js.mtrheadlight.xiamen.XiamenPsdTopRenderer 2>/dev/null \
    | grep -q 'drawPanel(.*SegmentPlanner\$Segment' && ok "$label 产物含分段 drawPanel" || bad "$label 产物缺分段 drawPanel"
  "$JAVAP" -p -classpath "$jar" dev.js.mtrheadlight.xiamen.sz.ShenzhenRouteCache 2>/dev/null \
    | grep -q 'xiamenDirectionArrow(long, int, float, boolean)' && ok "$label 产物含 xiamenDirectionArrow" || bad "$label 产物缺 xiamenDirectionArrow"
}
check_jar "Fabric v1.18.2" "$ROOTM/v1.18.2/build/libs/LTYs-Transit-Expansion-Decoration-1.18.2-3.0.0.jar"
check_jar "Fabric v1.19.2" "$ROOTM/v1.19.2/build/libs/LTYs-Transit-Expansion-Decoration-1.19.2-3.0.0.jar"
check_jar "Fabric v1.19.4" "$ROOTM/v1.19.4/build/libs/LTYs-Transit-Expansion-Decoration-1.19.4-3.0.0.jar"
check_jar "Forge forge-v1.18.2" "$ROOTM/forge-v1.18.2/build/libs/lted-forge-1.18.2-3.0.0.jar"
check_jar "Forge forge-v1.19.2" "$ROOTM/forge-v1.19.2/build/libs/lted-forge-1.19.2-3.0.0.jar"
check_jar "Forge forge-v1.19.4" "$ROOTM/forge-v1.19.4/build/libs/lted-forge-1.19.4-3.0.0.jar"

rm -rf "$TMP"
echo
if [ "$FAIL" -ne 0 ]; then echo "RESULT: FAIL"; exit 1; fi
echo "RESULT: PASS"
