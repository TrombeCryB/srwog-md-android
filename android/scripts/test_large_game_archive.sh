#!/usr/bin/env bash
# Optional full-size regression. Requires 16 GiB free for the archive and extracted files.
cd "$(dirname "$0")/../.." || exit 1
set -eu
D=${TMPDIR:-/tmp}
T=$(mktemp -d "$D/stored.XXXXXX")
trap 'rm -rf "$T"' EXIT
mkdir "$T/source" "$T/target"
javac --release 17 -d "$T" -sourcepath android/app/src/main/java:android/scripts android/scripts/GameArchiveTest.java android/scripts/SaveReviewTest.java
cat > "$T/Make.java" <<'JAVA'
package dev.wie.ps4recomp;
import java.nio.file.*;
class Make {
 public static void main(String[] args)throws Exception{
    Path f=Path.of(args[0],"app0/sce_sys/param.sfo");
    Files.createDirectories(f.getParent());
    Files.write(f,SaveReviewTest.metadata(null));
 }
}
JAVA
javac --release 17 -d "$T" -cp "$T" "$T/Make.java"
java -cp "$T" dev.wie.ps4recomp.Make "$T/source"
python3 - "$T/source" <<'PY'
import sys,pathlib
for n in ['guest_image.bin','app0/archive/common.zpsarc','app0/archive/battle.zpsarc','app0/movie/mv_archive.slim.cpk']:
 f=pathlib.Path(sys.argv[1])/n
 f.parent.mkdir(exist_ok=True,parents=True)
 with f.open('wb') as d:d.truncate(2100000000 if n=="app0/archive/common.zpsarc" else 1751536000)
PY
pair=$(python3 android/scripts/pack_local_data.py "$T/source" "$T/GameData.zip")
echo "$pair"
java -cp "$T" dev.wie.ps4recomp.GameArchiveTest "$T/GameData.zip" "$T/target" "${pair%% *}"
diff -qr "$T/source" "$T/target"
echo 'PASS full-size synthetic ZIP64 round trip'
