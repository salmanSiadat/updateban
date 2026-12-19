#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ECJ_JAR:?Set ECJ_JAR}"
: "${JSON_JAR:?Set JSON_JAR}"
src=app/src/main/java/ir/robino/releasewatch
out="$(mktemp -d)"
trap 'rm -rf "$out"' EXIT
java -jar "$ECJ_JAR" -proc:none -17 -encoding UTF-8 -cp "$JSON_JAR" -d "$out" \
  "$src"/{Rules,WatchBackup,WatchList,ThemeMode,ApkAssets,ApkTransferPolicy,RepoSearch,GitHubRelease,ReleaseStatus}.java tests/*.java
for suite in RulesTest ReleaseTest DownloadStatusTest DiscoveryTest WatchBackupTest ArchitecturePreferenceTest WatchListTest ApkTransferPolicyTest ThemeModeTest; do
    java -cp "$out:$JSON_JAR" "ir.robino.releasewatch.$suite"
done
