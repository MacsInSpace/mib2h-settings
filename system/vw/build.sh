#!/bin/bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Build the VW settings page (MibSettings.jar) and the shared hook it runs on (mhi2-ui-hook.jar and .version,
# hook/HOOK.md) for one firmware.
#   system/vw/build.sh <converted lsd.jar of the target firmware> <fresh work dir>
# Based on chrzanowy's mhi2-aid-carplay ui/build.sh. Needs JDK 11+ and Python 3.
set -euo pipefail
STOCK_JAR=${1:?converted lsd.jar}; W=${2:?fresh work dir}
H=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$H/../.." && pwd)
ASM_DIR=$REPO/third_party/asm
JAVA=java; JAVAC=javac
if [ -n "${JAVA_HOME:-}" ]; then JAVA="$JAVA_HOME/bin/java"; JAVAC="$JAVA_HOME/bin/javac"; fi
fail() { echo "FAIL: $*" >&2; exit 1; }
sha() { python3 -I -c 'import hashlib,sys; print(hashlib.sha256(open(sys.argv[1], "rb").read()).hexdigest())' "$1"; }
[ "$(sha "$ASM_DIR/asm-9.7.jar")" = adf46d5e34940bdf148ecdd26a9ee8eea94496a72034ff7141066b3eea5c4e9d ] || fail "asm-9.7.jar hash"
[ "$(sha "$ASM_DIR/asm-tree-9.7.jar")" = 62f4b3bc436045c1acb5c3ba2d8ec556ec3369093d7f5d06c747eb04b56d52b1 ] || fail "asm-tree-9.7.jar hash"
[ "$(sha "$ASM_DIR/asm-analysis-9.7.jar")" = 7bc6bcbc21379948a0c8c467fb0f864206e5b818f6bc0b546872f5c9f941556f ] || fail "asm-analysis-9.7.jar hash"
[ ! -e "$W" ] || fail "use a fresh output directory"
mkdir -p "$W"/{stock,helpers,tools,patched,tests,hook-only}
W=$(cd "$W" && pwd)
STOCK_JAR=$(cd "$(dirname "$STOCK_JAR")" && pwd)/$(basename "$STOCK_JAR")
AVH=de/vw/mib/view/internal/AbstractViewHandler.class
CP="$ASM_DIR/asm-9.7.jar:$ASM_DIR/asm-tree-9.7.jar:$ASM_DIR/asm-analysis-9.7.jar"
TOOLS_CP="$W/tools:$CP"

(cd "$W/stock" && unzip -q "$STOCK_JAR" "$AVH")
# the page's sources, with the VWG11 changes when the firmware is of that generation (system/vw/vwg11)
python3 -I "$H/vwg11/variant.py" "$H/src/org/mibsettings/vw" "$W/src" "$STOCK_JAR"
"$JAVAC" --release 8 -g:none -Xlint:-options -nowarn -cp "$STOCK_JAR" -d "$W/helpers" "$W"/src/*.java "$H"/hook/org/mhi2/uihook/*.java
"$JAVAC" -g:none -nowarn -cp "$CP" -d "$W/tools" "$H"/buildtools/*.java "$H"/patcher/*.java
"$JAVA" -cp "$TOOLS_CP" PatchMenuHook "$W/stock" "$W/helpers" "$W/patched"
"$JAVA" -cp "$TOOLS_CP" TestMenuHookPatch "$W/stock" "$W/patched"

# two files: the shared hook (the factory class with its five calls, and the small class they go to) and our page
python3 -I - "$W/patched" "$W" <<'PY'
from pathlib import Path
import hashlib, struct, sys, zipfile
root, out = Path(sys.argv[1]), Path(sys.argv[2])
def jar(target, made_by, wanted):
    classes = [p for p in sorted(root.rglob('*.class')) if p.relative_to(root).as_posix().startswith(wanted)]
    with zipfile.ZipFile(target, 'x') as z:
        entries = [('META-INF/MANIFEST.MF', b'Manifest-Version: 1.0\nCreated-By: ' + made_by + b'\n\n')]
        for path in classes:
            data = path.read_bytes()
            if data[:4] != b'\xca\xfe\xba\xbe' or struct.unpack('>H', data[6:8])[0] != 46:
                raise ValueError('not class version 46: ' + str(path))
            entries.append((path.relative_to(root).as_posix(), data))
        for name, data in entries:
            item = zipfile.ZipInfo(name, date_time=(1980, 1, 1, 0, 0, 0))
            item.compress_type = zipfile.ZIP_DEFLATED
            item.create_system = 3
            item.external_attr = 0o100644 << 16
            z.writestr(item, data)
    print('JAR', target.name, len(classes), 'classes', target.stat().st_size, hashlib.sha256(target.read_bytes()).hexdigest())
    return len(classes)
page, hook = out / 'MibSettings.jar', out / 'mhi2-ui-hook.jar'
n = jar(page, b'mib-settings VW page', 'org/mibsettings/') + jar(hook, b'mhi2-ui-hook', ('org/mhi2/uihook/', 'de/vw/mib/view/internal/'))
if n != len(list(root.rglob('*.class'))):
    raise ValueError('a class is in neither file')
stock = (out / 'stock/de/vw/mib/view/internal/AbstractViewHandler.class').read_bytes()
(out / 'mhi2-ui-hook.version').write_text('hook 1\nfactory %s\nbytes %d\n' % (hashlib.sha256(stock).hexdigest(), hook.stat().st_size))
PY

"$JAVA" -cp "$TOOLS_CP" RefCheck "$STOCK_JAR" "$W/MibSettings.jar" "$W/mhi2-ui-hook.jar"
classes=()
while IFS= read -r path; do classes+=("$path"); done < <(find "$W/patched" -name '*.class' | LC_ALL=C sort)
"$JAVA" -cp "$TOOLS_CP" Verify "$W/patched" "$STOCK_JAR" "${classes[@]}"

python3 -I "$H/vwg11/variant.py" "$H/test/org/mibsettings/vw" "$W/test-src" "$STOCK_JAR" tests
OURS="$W/MibSettings.jar:$W/mhi2-ui-hook.jar"
"$JAVAC" -g -nowarn -cp "$OURS:$STOCK_JAR:$CP" -d "$W/tests" "$W"/test-src/*.java "$H"/hook/test/org/mhi2/uihook/*.java
mkdir -p "$W/hooktest" "$W/unit/lsd/mhi2-ui.d"
"$JAVA" -Xverify:all -cp "$W/tests:$OURS:$STOCK_JAR:$CP" org.mhi2.uihook.TestHook "$W/hooktest"
# the page's own tests run through the hook and the registration the installer puts on the unit
cp "$H/sd/mib-settings.ext" "$W/unit/lsd/mhi2-ui.d/"
UNIT=-Dde.vw.mib.resources.directory=$W/unit/lsd/Resources/
"$JAVA" -Xverify:all "$UNIT" -Dmset.example="$REPO/apps/mib-cluster-map.msd" -Dmset.repo="$REPO" -cp "$W/tests:$OURS:$STOCK_JAR:$CP" org.mibsettings.vw.TestUi
# The row menu, on the firmware's own FlowList. Its curve class came out of the converter in a form Java's checker refuses
# on some trains (K3342), so this run is without the checker. Our classes are checked above and by Verify.
"$JAVA" -Xverify:none "$UNIT" -Dmset.example="$REPO/apps/mib-cluster-map.msd" -Dmset.repo="$REPO" -cp "$W/tests:$OURS:$STOCK_JAR:$CP" org.mibsettings.vw.TestUi row
mkdir -p "$W/hook-only/$(dirname "$AVH")"
cp "$W/patched/$AVH" "$W/hook-only/$AVH"
"$JAVA" -Xverify:all -cp "$W/tests:$W/hook-only:$STOCK_JAR:$CP" org.mibsettings.vw.TestNoHelper
echo "VW_BUILD_OK $W/MibSettings.jar $W/mhi2-ui-hook.jar"
