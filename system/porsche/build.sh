#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Build the Porsche PCM settings page (POG24) for one car of system/porsche/CARS.
#   system/porsche/build.sh <car> <its converted lsd.jar> <fresh work dir>
# The data side (Msd, Pages, Saver, ...) is the VW build's source under another package name, as on Audi.
set -euo pipefail
CAR=${1:?car name from CARS}; STOCK=${2:?converted lsd.jar}; W=${3:?fresh work dir}
H=$(cd "$(dirname "$0")" && pwd); REPO=$(cd "$H/../.." && pwd); VW=$REPO/system/vw; AU=$REPO/system/audi
fail() { echo "FAIL: $*" >&2; exit 1; }
[ ! -e "$W" ] || fail "use a fresh work directory"
read -r _ TRAIN A F B < <(grep "^$CAR " "$H/CARS") || fail "no car $CAR in CARS"
STOCK=$(cd "$(dirname "$STOCK")" && pwd)/$(basename "$STOCK")
mkdir -p "$W"/{raw,tools,out,tests}; W=$(cd "$W" && pwd)
CP=$(printf '%s:' "$REPO"/third_party/asm/*.jar)
python3 -I - "$STOCK" "$A" "$F" "$B" "$VW/src/org/mibsettings/vw" "$H/src" "$W/src" <<'PY'
import hashlib, pathlib, shutil, sys, zipfile
z = zipfile.ZipFile(sys.argv[1])
for name, want in zip(('Activator', 'pgen2high/SettingsScreenFactory', 'pgen2high/SettingsScreenBag1'), sys.argv[2:5]):
    got = hashlib.sha256(z.read('de/audi/tghu/settings/hmi/' + name + '.class')).hexdigest()
    if got != want: sys.exit('FAIL: %s is not the class this build was made for (%s)' % (name, got))
print('FACTORY_CLASSES_OK')
vw, out = pathlib.Path(sys.argv[5]), pathlib.Path(sys.argv[7])
shutil.copytree(sys.argv[6], out)
swap = {'Saver.java': [
    ('de.vw.mib.widgets.internal.ServiceManager.eventDispatcher == null', 'Hmi.service == null'),
    ('de.vw.mib.widgets.internal.ServiceManager.eventDispatcher.invoke(done)', 'Hmi.later(done)')],
    'UiLog.java': [('final class UiLog', 'public final class UiLog'),
                   ('static void log(String event, Throwable', 'public static void log(String event, Throwable')]}
for n in ('Msd', 'MsdSetting', 'Pages', 'Saver', 'Setting', 'UiLog'):
    s = (vw / (n + '.java')).read_text()
    for a, b in swap.get(n + '.java', []):
        if s.count(a) != 1: sys.exit('FAIL: %s.java changed, expected once: %s' % (n, a))
        s = s.replace(a, b)
    s = s.replace('org.mibsettings.vw', 'org.mibsettings.porsche')
    if 'de.vw.' in s: sys.exit('FAIL: VW class left in ' + n)
    (out / 'org/mibsettings/porsche' / (n + '.java')).write_text(s)
PY
find "$W/src" -name '*.java' > "$W/sources"
javac --release 8 -g:none -Xlint:-options -nowarn -cp "$STOCK" -d "$W/raw" @"$W/sources"
javac -nowarn -cp "$CP" -d "$W/tools" "$AU"/buildtools/*.java "$VW/buildtools/RefCheck.java" "$VW/buildtools/Verify.java"
java -cp "$W/tools:$CP" Lower "$W/raw" "$W/out"
python3 -I - "$W/out" "$W/MibSettings.jar" <<'PY'
from pathlib import Path
import hashlib, sys, zipfile
root, target = Path(sys.argv[1]), Path(sys.argv[2])
with zipfile.ZipFile(target, 'x') as z:
    def put(name, data):
        i = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0)); i.compress_type = zipfile.ZIP_DEFLATED
        i.create_system = 3; i.external_attr = 0o100644 << 16; z.writestr(i, data)
    put('META-INF/MANIFEST.MF', b'Manifest-Version: 1.0\nCreated-By: mib-settings Porsche page\n\n')
    n = 0
    for p in sorted(root.rglob('*.class')): put(p.relative_to(root).as_posix(), p.read_bytes()); n += 1
print('JAR', n, 'classes', target.stat().st_size, hashlib.sha256(target.read_bytes()).hexdigest())
PY
java -cp "$W/tools:$CP" RefCheck "$STOCK" "$W/MibSettings.jar"
classes=(); while IFS= read -r p; do classes+=("$p"); done < <(find "$W/out" -name '*.class' | LC_ALL=C sort)
java -cp "$W/tools:$CP" Verify "$W/out" "$STOCK" "${classes[@]}" > "$W/verify.txt" || { cat "$W/verify.txt"; fail "verify"; }
javac -g -nowarn -cp "$W/MibSettings.jar:$STOCK" -d "$W/tests" "$H"/test/org/mibsettings/porsche/*.java "$H"/test/fake/*.java
java -Xverify:all -Dmset.repo="$REPO" -cp "$W/tests:$W/MibSettings.jar:$STOCK" org.mibsettings.porsche.TestPorsche
echo "PORSCHE_BUILD_OK $CAR $TRAIN"
