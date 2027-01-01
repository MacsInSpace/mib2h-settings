#!/bin/sh
# mib-settings VW test build: take the settings page out again.
# Removes exactly the "# mib-settings" line from lsd.sh, then the jar and the registrations. The menu hook that all mods
# share goes with the last of them: it stays while another mod is registered or another part of lsd.sh loads it.
# The lsd.sh backup (lsd.sh.before_MibSettings) goes too once lsd.sh is exactly that file again;
# it is kept when another mod has changed lsd.sh since.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
case "$0" in
    /*) HERE=${0%/*} ;;
    *)  HERE=$(pwd)/${0%/*} ;;
esac
HERE=$(cd "$HERE" && pwd)
RESULT="$HERE/uninstall_result.txt"
# tests/test_vw_sd.sh sets MSET_TEST_APP (a copy, no mounts) and MSET_TEST_VERSION
APP=${MSET_TEST_APP:-/mnt/app}
app_rw() { [ -n "${MSET_TEST_APP:-}" ] || mount -uw $APP; }
app_ro() { [ -n "${MSET_TEST_APP:-}" ] || mount -ur $APP 2>/dev/null; }
LSD_DIR=$APP/eso/hmi/lsd
LSD=$LSD_DIR/lsd.sh
NEW=$LSD_DIR/lsd.sh.mset_new
SAVED=$LSD_DIR/lsd.sh.mset_old
MARK='# mib-settings'
HOOK=$LSD_DIR/mhi2-ui-hook.jar
REG=$LSD_DIR/mhi2-ui.d
HOOK_MARK='# mhi2-ui-hook'
WRITABLE=0
same_file()
{
    awk 'NR == FNR { a[FNR] = $0; n = FNR; next }
         { if (a[FNR] != $0) d = 1; m = FNR }
         END { if (d || m != n) exit 1 }' "$1" "$2"
}
say() { echo "$*"; echo "$*" >> "$RESULT"; }
done_ro() { if [ "$WRITABLE" -eq 1 ]; then rm -f "$NEW"; app_ro; fi; }
fail() { say "FAILED: $*"; done_ro; exit 1; }

if [ -z "${MSET_TEST_APP:-}" ] && [ ! -w "$HERE" ]; then mount -uw "${HERE%/*}" 2>/dev/null; fi
: > "$RESULT"
say "mib-settings uninstall  $(date 2>/dev/null)"
[ -r "$LSD" ] || fail "missing $LSD"
N=$(grep -c "$MARK" "$LSD")
DROP_HOOK=1
for e in "$REG"/*.ext; do
    if [ -f "$e" ] && [ "${e##*/}" != mib-settings.ext ]; then DROP_HOOK=0; say "Menu hook: stays, ${e##*/} uses it."; fi
done
if grep -v "$HOOK_MARK\$" "$LSD" | grep -q 'mhi2-ui-hook[.]jar'; then DROP_HOOK=0; say "Menu hook: stays, another mod loads it."; fi
if [ "$DROP_HOOK" -eq 1 ]; then N=$((N + $(grep -c "$HOOK_MARK\$" "$LSD"))); fi
app_rw || fail "could not make $APP writable"
WRITABLE=1
if [ "$N" -gt 0 ]; then
    # only lines that end with the mark and are our if-line
    awk -v m="$MARK" -v hm="$HOOK_MARK" -v h="$DROP_HOOK" '
        function is(t, k) { return substr(t, length(t) - length(k) + 1) == k && index(t, "if [ -f ") == 1 }
        is($0, m) || (h + 0 && is($0, hm)) { next } { print }' \
        "$LSD" > "$NEW" || fail "could not write $NEW"
    L1=$(wc -l < "$LSD"); L2=$(wc -l < "$NEW")
    [ $((L1 - L2)) -eq "$N" ] || fail "expected to remove $N line(s), the result differs; lsd.sh not changed"
    grep -q '^\$J9 ' "$NEW" || fail "Java launch line missing in the result; lsd.sh not changed"
    cp -p "$LSD" "$SAVED" || fail "could not keep a copy of lsd.sh"
    chmod 777 "$NEW" 2>/dev/null      # as the factory has it
    sync
    mv -f "$NEW" "$LSD" || fail "could not replace lsd.sh"
    sync
    if grep -q "$MARK" "$LSD"; then cp -p "$SAVED" "$LSD"; sync; fail "line still there; lsd.sh restored"; fi
    say "lsd.sh: mib-settings line removed (previous copy: $SAVED)."
else
    say "lsd.sh has no mib-settings line."
fi
# the jar only after the line is gone (lsd.sh never points at a missing file, and if it
# did, its if-test skips it)
if [ -f "$LSD_DIR/jars/MibSettings.jar" ]; then
    if rm -f "$LSD_DIR/jars/MibSettings.jar"; then say "Jar removed from $LSD_DIR/jars."; fi
fi
if [ -f "$REG/mib-settings.ext" ]; then rm -f "$REG/mib-settings.ext"; fi
if [ "$DROP_HOOK" -eq 1 ]; then
    if [ -f "$HOOK" ]; then say "Menu hook removed: no other mod uses it."; fi
    rm -f "$HOOK" "${HOOK%.jar}.version"
    rm -rf "$REG"
fi
if [ -d "$LSD_DIR/mibsettings" ]; then
    if rm -rf "$LSD_DIR/mibsettings"; then say "Registrations removed."; fi
fi
if [ -f "$APP/eso/hmi/engdefs/mib-settings.esd" ]; then
    if rm -f "$APP/eso/hmi/engdefs/mib-settings.esd"; then say "Green menu screen removed (gone after the restart)."; fi
fi
BACKUP=$LSD_DIR/lsd.sh.before_MibSettings
if [ -f "$BACKUP" ]; then
    if same_file "$BACKUP" "$LSD"; then
        rm -f "$BACKUP" "$SAVED"
        say "lsd.sh is the file from before the install again; its backup copies are removed."
    else
        say "lsd.sh was changed by something else since; backup kept: $BACKUP"
    fi
fi
sync
done_ro
say "MSET_UNINSTALL_OK"
say "Done. Restart the unit."
exit 0
