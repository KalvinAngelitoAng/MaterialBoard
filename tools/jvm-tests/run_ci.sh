#!/bin/sh
# Runs the JVM tests that need no phone: design/tokens, the spring engine, materialBoard's logic and materialVault.
# Used by .github/workflows/ci.yml; runs the same on a laptop. From the project root:
#     sh tools/jvm-tests/run_ci.sh path/to/android.jar path/to/kotlin-stdlib.jar
# Needs kotlinc (2.x) and a JDK 17+ on PATH. Long tests (Test3, Test5, Test6, Test9, Test14) are left out: see README.md.
set -e
AJ=${1:?android.jar}
KS=${2:?kotlin-stdlib.jar}
OUT=${TMPDIR:-/tmp}/materialforu-ci-tests
rm -rf "$OUT"; mkdir -p "$OUT"
KC="kotlinc -J-Xmx3g -no-stdlib -nowarn"
fail=0

run() {   # run <name> <classpath> <main class> [args…]
    name=$1; cp=$2; main=$3; shift 3
    echo "== $name"
    if java -Xmx2g -cp "$cp" "$main" "$@" > "$OUT/$name.log" 2>&1; then
        tail -n 1 "$OUT/$name.log"
    else
        grep -v '^PASS' "$OUT/$name.log" | tail -n 40; echo "!! $name FAILED"; fail=1
    fi
}

echo "== compiling :design:tokens (plain Kotlin)"
$KC -cp "$KS" -d "$OUT/tokens" $(find design/tokens/src/main/java -name '*.kt')
$KC -cp "$OUT/tokens:$KS" -d "$OUT/t28" tools/jvm-tests/Test28.kt
run Test28 "$OUT/t28:$OUT/tokens:$KS" Test28Kt

echo "== compiling :design:view and :board"
$KC -cp "$OUT/tokens:$AJ:$KS" -d "$OUT/mbui" $(find design/view/src/main/java -name '*.kt')
$KC -cp "$OUT/mbui:$OUT/tokens:$AJ:$KS" -d "$OUT/board" $(find board/src/main/java -name '*.kt')
B="$OUT/board:$OUT/mbui:$OUT/tokens"

$KC -cp "$B:$AJ:$KS" -d "$OUT/tcore" tools/jvm-tests/Test.kt tools/jvm-tests/Test2.kt tools/jvm-tests/Test7.kt \
    tools/jvm-tests/Test8.kt tools/jvm-tests/Test10.kt
run Test "$OUT/tcore:$B:$AJ:$KS" TestKt              # layout, autocorrect, glide
run Test2 "$OUT/tcore:$B:$AJ:$KS" Test2Kt            # clipboard + learned data
run Test7 "$OUT/tcore:$B:$AJ:$KS" Test7Kt            # dictionaries
run Test8 "$OUT/tcore:$B:$AJ:$KS" Test8Kt            # emoji
run Test10 "$OUT/tcore:$B:$AJ:$KS" Test10Kt          # crash safety, corrupt files, threads
for n in 12 13 15 16 18 19; do
    $KC -cp "$B:$AJ:$KS" -d "$OUT/t$n" tools/jvm-tests/Test$n.kt
    run Test$n "$OUT/t$n:$B:$AJ:$KS" Test${n}Kt
done

echo "== materialVault"
sh tools/jvm-tests/run_vault_tests.sh "$AJ" "$KS" || fail=1

[ $fail -eq 0 ] && echo "ALL CI JVM TESTS PASSED" || { echo "SOME TESTS FAILED"; exit 1; }
