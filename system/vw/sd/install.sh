#!/bin/sh
# mib-settings VW test build: add the settings page, opened from a HOME tile.
#
# The jar is copied to the unit (lsd/jars, beside the other mods' jars) and lsd.sh gets
# one line that adds it:
#   if [ -f "$BASE_DIR/lsd/jars/MibSettings.jar" ]; then BOOTCLASSPATH=...; fi # mib-settings
# The page runs on the menu hook that all mods share (CONTRACT.md part 1, system/vw/hook/HOOK.md): a hook that is
# already on the unit is used as it is; without one, ours goes in with a line of its own (# mhi2-ui-hook).
# Not from the card: the unit mounts the SD card after lsd.sh has started the HMI, so a
# card path is never there at boot (first car test, 8 Dec 2026).
# Way back without a shell: green menu > MibSettings > Page off (factory screen), or
# Uninstall from the green menu or with an UNINSTALL file and the software update.
#
# Rule: check -> back up -> write -> read back. Nothing is written until every
# check has passed. The unit's shell is pdksh 5.2.14: no set -e, no cmp/diff.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH

case "$0" in
    /*) HERE=${0%/*} ;;
    *)  HERE=$(pwd)/${0%/*} ;;
esac
HERE=$(cd "$HERE" && pwd)
RESULT="$HERE/install_result.txt"
# tests/test_vw_sd.sh sets MSET_TEST_APP (a copy, no mounts) and MSET_TEST_VERSION
APP=${MSET_TEST_APP:-/mnt/app}
app_rw() { [ -n "${MSET_TEST_APP:-}" ] || mount -uw $APP; }
app_ro() { [ -n "${MSET_TEST_APP:-}" ] || mount -ur $APP 2>/dev/null; }
LSD_DIR=$APP/eso/hmi/lsd
LSD=$LSD_DIR/lsd.sh
NEW=$LSD_DIR/lsd.sh.mset_new
BACKUP=$LSD_DIR/lsd.sh.before_MibSettings
SAVED=$LSD_DIR/lsd.sh.mset_old
APPS=$LSD_DIR/mibsettings/apps
JAR=
UNIT_JAR=$LSD_DIR/jars/MibSettings.jar
# green menu screen: shipped with /fs/sda0 paths, installed pointing at this card
ESD_SRC=$HERE/GEM/mib-settings.esd
ENGDEFS=$APP/eso/hmi/engdefs
ESD=$ENGDEFS/mib-settings.esd
MARK='# mib-settings'
LINE="if [ -f \"\$BASE_DIR/lsd/jars/MibSettings.jar\" ]; then BOOTCLASSPATH=\"\$BOOTCLASSPATH -Xbootclasspath/p:\$BASE_DIR/lsd/jars/MibSettings.jar\"; fi $MARK"
HOOK=$LSD_DIR/mhi2-ui-hook.jar
HOOK_VER=$LSD_DIR/mhi2-ui-hook.version
REG=$LSD_DIR/mhi2-ui.d
HOOK_MARK='# mhi2-ui-hook'
HOOK_LINE="if [ -f \"\$BASE_DIR/lsd/mhi2-ui-hook.jar\" ]; then BOOTCLASSPATH=\"\$BOOTCLASSPATH -Xbootclasspath/p:\$BASE_DIR/lsd/mhi2-ui-hook.jar\"; fi $HOOK_MARK"
WRITABLE=0

say() { echo "$*"; echo "$*" >> "$RESULT"; }
done_ro() { if [ "$WRITABLE" -eq 1 ]; then rm -f "$NEW"; app_ro; fi; }
fail() { say "FAILED: $*"; say "Nothing more was changed."; done_ro; exit 1; }
same_file()
{
    awk 'NR == FNR { a[FNR] = $0; n = FNR; next }
         { if (a[FNR] != $0) d = 1; m = FNR }
         END { if (d || m != n) exit 1 }' "$1" "$2"
}

# word <file> <name>: the value of a line "name value" in a hook's .version file
word() { awk -v n="$2" '$1 == n { sub(/\r$/, "", $2); print $2; exit }' "$1" 2>/dev/null; }
size() { wc -c < "$1" 2>/dev/null | awk '{ print $1 }'; }
number() { case "$1" in ''|*[!0-9]*) return 1 ;; esac; return 0; }
# the other mods registered on the shared hook
others() { for e in "$REG"/*.ext; do if [ -f "$e" ] && [ "${e##*/}" != mib-settings.ext ]; then echo "${e##*/}"; fi; done; }

# the card is read-only when this runs from the green menu
if [ -z "${MSET_TEST_APP:-}" ] && [ ! -w "$HERE" ]; then mount -uw "${HERE%/*}" 2>/dev/null; fi
: > "$RESULT"
say "mib-settings install (VW test build)  $(date 2>/dev/null)"
say "Card folder: $HERE"

# ---- checks (nothing written yet) ----
TRAIN=unknown
for f in ${MSET_TEST_VERSION:-/net/rcc/dev/shmem/version.txt /dev/shmem/version.txt}; do
    if [ -r "$f" ]; then
        TRAIN=$(grep "Current train" "$f" | sed 's/Current train = //' | sed -e 's|["'"'"']||g' | sed 's/\r//')
        break
    fi
done
say "Train: $TRAIN"
# a line is a train, then the jar made for it if it is not MibSettings.jar (the SEAT 800x480 build)
# and, for a train whose firmware we don't have, the size its menu software must have
SIZE=
while read -r T J Z; do
    case "$T" in ''|'#'*) continue ;; esac
    # units report a numbered variant of the train: MHI2_ER_VWG13_P4521_2
    case "$TRAIN" in "$T"|"$T"_[0-9]*) JAR=$HERE/${J:-MibSettings.jar}; SIZE=$Z ;; esac
done < "$HERE/TRAINS"
[ -n "$JAR" ] || fail "this build is made for the trains in TRAINS only. Yours is $TRAIN."
[ -f "$JAR" ] || fail "${JAR##*/} is missing from $HERE"
if [ -n "$SIZE" ]; then
    GOT=$(ls -lL "${MSET_TEST_JXE:-/ifs/lsd.jxe}" 2>/dev/null | awk '{ print $5 }')
    [ "$GOT" = "$SIZE" ] || fail "this unit's menu software is ${GOT:-?} bytes, not the $SIZE this page was made for."
fi
say "Jar: ${JAR##*/}"
case "$JAR" in *' '*|*'"'*) fail "card path has a space or quote: $JAR" ;; esac
[ -r "$LSD" ] || fail "missing $LSD"
grep -q '^\$J9 ' "$LSD" || fail "no Java launch line in lsd.sh (not the VW layout)"
grep -q 'Xbootclasspath/a:/ifs/lsd.jxe' "$LSD" || fail "no main class path line in lsd.sh (not the VW layout)"
if grep -q 'find \$BASE_DIR/lsd/jars' "$LSD"; then fail "Audi lsd.sh layout; this build is VW only"; fi
for other in pmcp-ui.jar settings-v2 cpmap-settings; do
    if grep -q "$other" "$LSD"; then
        fail "lsd.sh loads $other, another settings page that replaces the same factory class. Remove it first."
    fi
done
# chrzanowy's mod names its jars in a list of its own, not in lsd.sh. Its page fits beside ours once it is on the shared hook.
if grep -q pmcp-ui "$APP/carplaymaps/HMI_BOOT" 2>/dev/null && ! grep -q 'com[.]pmcp[.]ui[.]MenuHook' "$REG"/*.ext 2>/dev/null; then
    fail "the settings page of mhi2-aid-carplay (pmcp-ui) is installed and brings its own menu hook. Two can't work side by side yet: switch it off there first (Off ui)."
fi

# the shared hook: what is there, and does it fit
NEW_HOOK=$HERE/mhi2-ui-hook${JAR##*/MibSettings}
NEW_VER=${NEW_HOOK%.jar}.version
[ -f "$NEW_HOOK" ] && [ -f "$NEW_VER" ] && [ -f "$HERE/mib-settings.ext" ] || fail "${NEW_HOOK##*/}, its .version or mib-settings.ext is missing from $HERE"
N_API=$(word "$NEW_VER" hook); N_FACTORY=$(word "$NEW_VER" factory)
number "$N_API" && [ -n "$N_FACTORY" ] && [ "$(word "$NEW_VER" bytes)" = "$(size "$NEW_HOOK")" ] || fail "${NEW_HOOK##*/} and its .version don't belong together. Copy the card again."
OTHERS=$(others)
PUT_HOOK=1
if [ -f "$HOOK" ] || [ -f "$HOOK_VER" ]; then
    U_API=$(word "$HOOK_VER" hook); U_FACTORY=$(word "$HOOK_VER" factory)
    if [ -n "$U_FACTORY" ] && [ "$U_FACTORY" != "$N_FACTORY" ]; then
        fail "the menu hook on this unit was made for another firmware. It is not replaced; uninstall the mod that brought it first."
    fi
    if number "$U_API" && [ -n "$U_FACTORY" ] && [ -f "$HOOK" ] && [ "$(word "$HOOK_VER" bytes)" = "$(size "$HOOK")" ]; then
        if [ "$U_API" -ge "$N_API" ]; then PUT_HOOK=0; fi
    elif [ -n "$OTHERS" ]; then
        fail "the menu hook on this unit and its .version don't agree, and other mods use it: $(echo $OTHERS). Install that mod again first."
    else
        say "The menu hook on the unit is incomplete and only ours: it is written again."
    fi
elif [ -n "$OTHERS" ]; then
    fail "other mods are registered ($(echo $OTHERS)), but the menu hook is missing. Install that mod again first."
fi

# our line, and the hook's line unless another mod's part of lsd.sh loads the hook
has_line() { awk -v l="$1" '$0 == l { n++ } END { exit n == 1 ? 0 : 1 }' "$LSD"; }
OLD_LINES=$(grep -c "$MARK" "$LSD")
WANT_HOOK_LINE=1
if grep -v "$HOOK_MARK\$" "$LSD" | grep -q 'mhi2-ui-hook[.]jar'; then WANT_HOOK_LINE=0; fi
INSTALLED_LINE=0
if [ "$OLD_LINES" -eq 1 ] && has_line "$LINE"; then
    if [ "$WANT_HOOK_LINE" -eq 0 ] || has_line "$HOOK_LINE"; then
        say "Already installed (lsd.sh has this mib-settings line)."
        INSTALLED_LINE=1
    fi
fi
[ -d "$LSD_DIR/jars" ] || fail "missing $LSD_DIR/jars"
JAR_KB=$(( ($(wc -c < "$JAR") + $(wc -c < "$NEW_HOOK") + 1023) / 1024 ))
FREE_KB=$(df -k "$LSD_DIR/jars" 2>/dev/null | awk 'NR == 2 { print $4 }')
case "$FREE_KB" in ''|*[!0-9]*) FREE_KB= ;; esac
if [ -n "$FREE_KB" ] && [ "$FREE_KB" -lt $((JAR_KB + 256)) ]; then
    fail "not enough room in $LSD_DIR/jars (${FREE_KB} KB free, needs $((JAR_KB + 256)) KB)"
fi

# ---- write ----
app_rw || fail "could not make $APP writable"
WRITABLE=1

# put <from> <to>: copy beside, read back, rename
put()
{
    cp "$1" "$2.mset_new" || { rm -f "$2.mset_new"; fail "could not copy ${1##*/}"; }
    same_file "$1" "$2.mset_new" || { rm -f "$2.mset_new"; fail "${1##*/}: the copy on the unit does not match the card's"; }
    mv -f "$2.mset_new" "$2" || fail "could not put ${2##*/} in place"
    chmod 644 "$2" 2>/dev/null
}
# the hook, then our registration, then the page: until the lines are in lsd.sh nothing loads them
if [ "$PUT_HOOK" -eq 1 ]; then
    put "$NEW_HOOK" "$HOOK"
    put "$NEW_VER" "$HOOK_VER"
    say "Menu hook: $HOOK (version $N_API)"
else
    say "Menu hook: the one on the unit is used (version $U_API)."
fi
mkdir -p "$REG" || fail "could not create $REG"
put "$HERE/mib-settings.ext" "$REG/mib-settings.ext"
# the jar first: the line only loads it when it is there
cp "$JAR" "$UNIT_JAR.mset_new" || fail "could not copy the jar to $LSD_DIR/jars"
same_file "$JAR" "$UNIT_JAR.mset_new" || { rm -f "$UNIT_JAR.mset_new"; fail "jar copy does not match the card's"; }
mv -f "$UNIT_JAR.mset_new" "$UNIT_JAR" || fail "could not put the jar in place"
chmod 644 "$UNIT_JAR" 2>/dev/null
say "Jar: $UNIT_JAR"

if [ "$INSTALLED_LINE" -eq 0 ]; then
    # from before the first install: the uninstaller compares with it, nobody ever puts it back (CONTRACT.md)
    if [ ! -f "$BACKUP" ]; then
        cp -p "$LSD" "$BACKUP" || fail "could not back up lsd.sh"
        say "Backup: $BACKUP"
    fi
    # as it is now, other mods' changes included: the only copy a failed write below goes back to
    cp -p "$LSD" "$SAVED" || fail "could not back up lsd.sh"
    same_file "$LSD" "$SAVED" || fail "the copy of lsd.sh does not match"
    # lines of earlier builds go; ours go before the first launch line; every other line stays
    awk -v l="$LINE" -v m="$MARK" -v hl="$HOOK_LINE" -v hm="$HOOK_MARK" -v w="$WANT_HOOK_LINE" '
        function is(t, k) { return substr(t, length(t) - length(k) + 1) == k && index(t, "if [ -f ") == 1 }
        is($0, m) || is($0, hm) { next }
        /^\$J9 / && !d { if (w) print hl; print l; d = 1 } { print }' "$LSD" > "$NEW" || fail "could not write $NEW"
    awk -v l="$LINE" -v m="$MARK" -v hl="$HOOK_LINE" -v hm="$HOOK_MARK" -v w="$WANT_HOOK_LINE" '
        function is(t, k) { return substr(t, length(t) - length(k) + 1) == k && index(t, "if [ -f ") == 1 }
        FNR == 1 { file++ }
        file == 1 { if (is($0, m) || is($0, hm)) next; a[++n] = $0; next }
        $0 == l { added++; next }
        $0 == hl { hooks++; next }
        { if (a[++k] != $0) bad = 1 }
        END { exit (bad || k != n || added != 1 || hooks + 0 != w + 0) ? 1 : 0 }' "$LSD" "$NEW" || fail "check of the new lsd.sh failed"
    if [ "$OLD_LINES" -gt 0 ]; then say "lsd.sh: the earlier mib-settings line replaced."; fi
    awk -v l="$LINE" '$0 == l { s = 1; next } s && /^\$J9 / { ok = 1 } s { s = 0 } END { exit ok ? 0 : 1 }' "$NEW" ||
        fail "our line is not directly before the Java launch line"
    chmod 777 "$NEW" 2>/dev/null      # as the factory has it
    sync
    mv -f "$NEW" "$LSD" || fail "could not replace lsd.sh"
    sync
    grep -q "$MARK" "$LSD" || { cp -p "$SAVED" "$LSD"; sync; fail "read back failed; lsd.sh is as it was before this run"; }
    rm -f "$SAVED"
    say "lsd.sh: line added."
fi

mkdir -p "$APPS" || fail "could not create $APPS"
for m in "$HERE"/apps/*.msd "$HERE"/apps/*.idx; do
    [ -f "$m" ] || continue
    cp "$m" "$APPS/" || fail "could not copy $m"
    case "$m" in *.msd) say "Registered: ${m##*/}" ;; esac
done
# the setter the page runs to save (core/sh/mset.sh); read back like the jar
if [ -f "$HERE/mset.sh" ]; then
    cp "$HERE/mset.sh" "$LSD_DIR/mibsettings/mset.sh.mset_new" &&
        same_file "$HERE/mset.sh" "$LSD_DIR/mibsettings/mset.sh.mset_new" &&
        mv -f "$LSD_DIR/mibsettings/mset.sh.mset_new" "$LSD_DIR/mibsettings/mset.sh" ||
        { rm -f "$LSD_DIR/mibsettings/mset.sh.mset_new"; fail "could not install the setter mset.sh"; }
    chmod 755 "$LSD_DIR/mibsettings/mset.sh" 2>/dev/null
    say "Setter: $LSD_DIR/mibsettings/mset.sh (the page can save)"
else
    say "No mset.sh on the card: the page shows values only."
fi
# the HOME tile's icon (a missing icon leaves the tile without a picture, nothing else).
# Skoda's menu has picture tiles, so Skoda trains (MHI2_*_SKG*) get a picture tile
# (pepsonEL, #349); VW and SEAT keep the rocket.
TILE=tile.png
case "$TRAIN" in MHI2_*_SKG*) if [ -f "$HERE/icons/tile_skoda.png" ]; then TILE=tile_skoda.png; fi ;; esac
if [ -f "$HERE/icons/$TILE" ]; then
    cp "$HERE/icons/$TILE" "$LSD_DIR/mibsettings/tile.png" && say "HOME tile icon installed ($TILE)." ||
        say "Note: the HOME tile icon could not be copied."
fi
if [ -f "$ESD_SRC" ] && [ -d "$ENGDEFS" ]; then
    sed "s|\"/fs/sda0/MibSettings/|\"$HERE/|g" "$ESD_SRC" > "$ESD.mset_new" || fail "could not write $ESD.mset_new"
    if grep -q "\"$HERE/status.sh\"" "$ESD.mset_new"; then
        mv -f "$ESD.mset_new" "$ESD" || fail "could not install the green menu screen"
        say "Green menu: MibSettings screen installed (runs from $HERE)."
    else
        rm -f "$ESD.mset_new"
        say "Green menu: screen not installed (path rewrite check failed)."
    fi
fi
sync
done_ro
say ""
say "MSET_INSTALL_OK"
say "Done. Restart the unit (hold the power button ~10 s), then open"
say "MENU > Add-on settings (the rocket tile)."
say "To keep the factory screen: green menu > MibSettings > Page off, then restart."
say "To remove it: green menu > MibSettings > Uninstall, or an UNINSTALL file and the software update."
exit 0
