#!/bin/sh
# Compiles :design:tokens, :design:view and the whole :vault module against android.jar, then runs materialVault's JVM tests (Test20..Test27).
# Run from the project root:
#     sh tools/jvm-tests/run_vault_tests.sh path/to/android.jar path/to/kotlin-stdlib.jar
# Needs kotlinc (1.9 or 2.x) and a JDK 17+ on PATH. Test23 also uses python3 with argon2-cffi + cryptography when present.
set -e
AJ=${1:?android.jar}
KS=${2:?kotlin-stdlib.jar}
OUT=${TMPDIR:-/tmp}/materialvault-tests
rm -rf "$OUT"; mkdir -p "$OUT"
KC="kotlinc -J-Xmx3g -no-stdlib -nowarn"

echo "== compiling :design:tokens, :design:view and :vault"
$KC -cp "$KS" -d "$OUT/tokens" $(find design/tokens/src/main/java -name '*.kt')
$KC -cp "$OUT/tokens:$AJ:$KS" -d "$OUT/mbui" $(find design/view/src/main/java -name '*.kt')
$KC -cp "$OUT/mbui:$OUT/tokens:$AJ:$KS" -d "$OUT/vault" $(find vault/src/main/java -name '*.kt')

fail=0
for n in 20 21 22 23 24 25 26 27; do
    echo "== Test$n"
    $KC -cp "$OUT/vault:$OUT/mbui:$OUT/tokens:$AJ:$KS" -d "$OUT/t$n" tools/jvm-tests/Test$n.kt
    # pure-JVM code only at run time: android.jar is not on the class path, so nothing can silently hit a stub
    if java -cp "$OUT/t$n:$OUT/vault:$OUT/tokens:$KS" Test${n}Kt > "$OUT/t$n.log" 2>&1; then
        tail -n 1 "$OUT/t$n.log"
    else
        grep -v '^PASS' "$OUT/t$n.log"; fail=1
    fi
done
[ $fail -eq 0 ] && echo "ALL MATERIALVAULT TESTS PASSED" || { echo "SOME TESTS FAILED"; exit 1; }
