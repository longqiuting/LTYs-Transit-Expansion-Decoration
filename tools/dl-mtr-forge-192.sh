#!/usr/bin/env bash
# 分块并发下载 MTR Forge 1.19.2-3.2.2-hotfix-1（cdn.modrinth.com 单连接限速 ~25 KB/s）
# 每块 2 MiB，12 路并发，块内断点续传；卡住的连接 20s 内无 2KB/s 就重试。
set -uo pipefail
URL="https://cdn.modrinth.com/data/XKPAmI6u/versions/vkmzH7aU/MTR-forge-1.19.2-3.2.2-hotfix-1.jar"
OUT="D:/MC-MTR-JS/mtr-headlight/libs/MTR-forge-1.19.2-3.2.2-hotfix-1.jar"
SIZE=62229168
TMP="D:/MC-MTR-JS/mtr-headlight/.dl-192b"
CHUNK=$((2 * 1024 * 1024))
N=$(( (SIZE + CHUNK - 1) / CHUNK ))
rm -rf "$TMP"; mkdir -p "$TMP"

fetch() {
  i=$1
  S=$(( i * CHUNK )); E=$(( S + CHUNK - 1 )); [ $E -ge $SIZE ] && E=$((SIZE-1))
  want=$(( E - S + 1 ))
  f="$TMP/part.$i"
  for try in $(seq 1 40); do
    have=0; [ -f "$f" ] && have=$(stat -c %s "$f")
    [ "$have" -ge "$want" ] && return 0
    curl -sS -L --connect-timeout 20 --max-time 300 \
      --speed-limit 2000 --speed-time 20 \
      -r "$((S + have))-$E" -o "$f.part" "$URL" 2>/dev/null
    if [ -f "$f.part" ]; then
      cat "$f.part" >> "$f"; rm -f "$f.part"
    fi
  done
  return 1
}
export -f fetch
export URL SIZE CHUNK TMP

seq 0 $((N-1)) | xargs -P 12 -I{} bash -c 'fetch {}' || true

ok=1
for i in $(seq 0 $((N-1))); do
  S=$(( i * CHUNK )); E=$(( S + CHUNK - 1 )); [ $E -ge $SIZE ] && E=$((SIZE-1))
  want=$(( E - S + 1 )); have=$(stat -c %s "$TMP/part.$i" 2>/dev/null || echo 0)
  if [ "$have" -ne "$want" ]; then echo "part $i: $have / $want"; ok=0; fi
done
[ $ok -eq 1 ] || { echo "INCOMPLETE"; exit 1; }

: > "$OUT.tmp"
for i in $(seq 0 $((N-1))); do cat "$TMP/part.$i" >> "$OUT.tmp"; done
GOT=$(stat -c %s "$OUT.tmp")
echo "size: $GOT expected: $SIZE"
[ "$GOT" -eq "$SIZE" ] || { echo "SIZE MISMATCH"; exit 1; }
mv -f "$OUT.tmp" "$OUT"
rm -rf "$TMP"
echo "sha1: $(sha1sum "$OUT" | cut -d' ' -f1)"
echo "OK $OUT"
