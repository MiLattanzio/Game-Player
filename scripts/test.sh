#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
node --test --test-isolation=none tests/*.test.cjs
mkdir -p build/tests
javac -d build/tests app/src/main/java/it/gameplayer/UserError.java app/src/main/java/it/gameplayer/Io.java app/src/main/java/it/gameplayer/SaveStore.java tests/StorageTest.java
java -cp build/tests it.gameplayer.StorageTest
javac -encoding UTF-8 -d build/tests app/src/main/java/it/gameplayer/ArchiveNames.java tests/ArchiveNamesTest.java
java -cp build/tests it.gameplayer.ArchiveNamesTest
javac -encoding UTF-8 -d build/tests app/src/main/java/it/gameplayer/ReleaseVersion.java app/src/main/java/it/gameplayer/ReleaseDownload.java tests/ReleaseVersionTest.java
java -cp build/tests it.gameplayer.ReleaseVersionTest
