#!/usr/bin/env bash
# 8-way ranged download with per-part resume + total-length/sha1 verification.
set -uo pipefail
URL="$1"; OUT="$2"; SZ="$3"; SHA1="${4:-}"
DIR="$OUT.parts"
rm -rf "$DIR"; mkdir -p "$DIR"
N=8
for i in $(seq 0 $((N-1))); do
  s=$(( SZ * i / N )); e=$(( SZ * (i+1) / N - 1 )); want=$(( e - s + 1 ))
  (
    f="$DIR/p$i"; : > "$f"
    for attempt in 1 2 3 4 5 6 7 8 9 10; do
      cur=$(stat -c%s "$f" 2>/dev/null || echo 0)
      [ "$cur" -ge "$want" ] && break
      curl -sL --retry 2 -m 900 -r "$((s+cur))-$e" "$URL" >> "$f"
    done
    echo "part $i done $(stat -c%s "$f")/$want"
  ) &
done
wait
cat "$DIR"/p* > "$OUT.part"
GOT=$(stat -c%s "$OUT.part")
echo "total: $GOT / $SZ"
if [ "$GOT" -ne "$SZ" ]; then echo "SIZE MISMATCH"; exit 1; fi
if [ -n "$SHA1" ]; then
  A=$(sha1sum "$OUT.part" | cut -d' ' -f1)
  echo "sha1: $A (want $SHA1)"
  [ "$A" = "$SHA1" ] || { echo "SHA1 MISMATCH"; exit 1; }
fi
mv "$OUT.part" "$OUT"
rm -rf "$DIR"
echo "OK -> $OUT"
