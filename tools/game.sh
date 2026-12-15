cd "$(dirname "$0")/.."
./gradlew compileGametestJava --console=plain > ../build.log 2>&1 || { grep -E "error:" -A3 ../build.log | head -60; exit 1; }
./gradlew runClientGameTest "$@" --console=plain > ../game.log 2>&1
echo "exit $?"
grep -v "unsafe terrain" ../game.log | grep -E "error:|/ERROR|/FATAL|AssertionError|Caused by|FAILED during APPLY|was not applied|BUILD|Gave up|at knot.*kingdomsmod" | grep -v "Perflib\|Anisotropic\|profile key" | cut -c1-220 | head -40
echo "$(find build/run -name '*.png' -path '*screenshot*' | wc -l) pictures"
