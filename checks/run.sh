#!/bin/sh
set -eu
cd "$(dirname "$0")/.."
out=$(mktemp -d)
trap 'rm -rf "$out"' EXIT
src=app/src/main/java/dev/death/audio
"${KOTLINC:-kotlinc}" "$src/ScanRules.kt" "$src/DriveStatus.kt" "$src/FolderLink.kt" checks/FolderRefresh.kt -include-runtime -d "$out/rules.jar"
for check in checks/*Test.java; do
  java -cp "$out/rules.jar" "$check"
done
java -cp "$out/rules.jar" FolderRefreshKt
