#!/bin/sh
# mib-settings (Audi A6/A7 C7.5): "Add-on settings" in the main menu, on or off, and its picture.
#   carousel.sh MAIN_MENU_ITEM 1|0    the page's setter runs this (mset.sh, "writer" in the .msd)
#   carousel.sh restore               the car's own two pictures back (uninstall)
#   carousel.sh check                 says which pictures are there; changes nothing
#
# The main menu is a 3D scene in one file, /eso/content.kzb. Our item uses an object of it that these cars never show,
# the roadside assistance call. Its two pictures (normal, selected) sit in the file unpacked, so a rocket of exactly the
# same length can take their place: 37040 bytes of 50 MB, the length of the file stays.
#
# Rule: check -> back up -> write -> read back. The file must have a length we know and hold exactly the car's two
# pictures (CRC, by gzip: the unit has no cksum). Anything else: nothing is written.
# The unit's shell is pdksh 5.2.14: no set -e, no cmp/diff.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
case "$0" in
    /*) HERE=${0%/*} ;;
    *)  HERE=$(pwd)/${0%/*} ;;
esac
# tests/test_audi_old_sd.sh sets MSET_TEST_APP (a copy, no mounts)
APP=${MSET_TEST_APP:-/mnt/app}
LSD_DIR=$APP/eso/hmi/lsd
SCENE=$APP/eso/content.kzb
CONF=$LSD_DIR/mibsettings/mib-settings.conf
# beside the mibsettings folder, not in it: an uninstall that can't put the pictures back must not lose them
BACKUP=$LSD_DIR/mibsettings.carousel_before
PROBE=$LSD_DIR/mibsettings.dd_probe
T=/tmp/mset_carousel.$$
WRITABLE=0
LEN=18518 GAP=4 BLOCK=4096
STOCK_ON=a8e7ab23 STOCK_OFF=1f44c83f

finish()
{
    rm -f "$T".*
    if [ "$WRITABLE" -eq 1 ]; then
        rm -f "$PROBE" "$CONF.mset_new"
        sync
        [ -n "${MSET_TEST_APP:-}" ] || mount -ur "$APP" 2>/dev/null
    fi
}
trap finish EXIT
fail() { echo "$*"; exit 1; }
app_rw()
{
    [ "$WRITABLE" -eq 1 ] && return 0
    [ -n "${MSET_TEST_APP:-}" ] || mount -uw "$APP" || fail "could not make $APP writable"
    WRITABLE=1
}
size() { N=$(wc -c < "$1"); echo $((N)); }
crc()
{
    gzip -c "$1" > "$T.gz" 2>/dev/null
    gzip -l -v "$T.gz" 2>/dev/null | awk 'NR == 2 { print $2 }'
    rm -f "$T.gz"
}

# where the first picture (selected) starts, by the length of the file; the other one follows it
locate()
{
    AT=
    [ -f "$SCENE" ] || return 1
    case "$(size "$SCENE")" in
        53066629) AT=42642737 ;;   # K3663 P3634 K3324 K3341
        48350446) AT=37874436 ;;   # K2570 K2589
        48346993) AT=37870983 ;;   # K0538 K0539
        47515914) AT=37098812 ;;   # P0040
        *) return 1 ;;
    esac
    FIRST=$((AT / BLOCK))
    HEAD=$((AT % BLOCK))
    COUNT=$(((HEAD + LEN + GAP + LEN + BLOCK - 1) / BLOCK))
    TAIL=$((COUNT * BLOCK - HEAD - LEN - GAP - LEN))
    SECOND=$((HEAD + LEN + GAP))
    return 0
}

# the blocks around both pictures, out of FILE into OUT
blocks() { dd if="$1" of="$2" bs=$BLOCK skip=$FIRST count=$COUNT 2>/dev/null && [ "$(size "$2")" -eq $((COUNT * BLOCK)) ]; }
piece() { dd if="$1" of="$2" bs=1 skip="$3" count="$4" 2>/dev/null && [ "$(size "$2")" -eq "$4" ]; }

# state BLOCKS: stock, rocket (ours, of this or an earlier version) or unknown
state()
{
    STATE=unknown
    piece "$1" "$T.a" $HEAD $LEN && piece "$1" "$T.b" $SECOND $LEN || return 0
    if [ "$(crc "$T.a")" = "$STOCK_ON" ] && [ "$(crc "$T.b")" = "$STOCK_OFF" ]; then
        STATE=stock
    elif grep 'mib-settings rocket' "$T.a" > /dev/null 2>&1 && grep 'mib-settings rocket' "$T.b" > /dev/null 2>&1; then
        STATE=rocket
    fi
    return 0
}
now()
{
    locate || { STATE=none; return 0; }
    STATE=unknown
    if blocks "$SCENE" "$T.now"; then state "$T.now"; fi
    return 0
}

# this unit's dd must write into the middle of a file and leave the rest: tried on a small one first
dd_ok()
{
    dd if=/dev/zero of="$PROBE" bs=$BLOCK count=4 2>/dev/null || return 1
    echo "mib-settings probe" > "$T.p"
    dd if="$T.p" of="$PROBE" bs=$BLOCK seek=1 conv=notrunc 2>/dev/null || return 1
    [ "$(size "$PROBE")" -eq $((4 * BLOCK)) ] || return 1
    dd if="$PROBE" of="$T.q" bs=$BLOCK skip=1 count=1 2>/dev/null
    grep 'mib-settings probe' "$T.q" > /dev/null 2>&1 || return 1
    rm -f "$PROBE"
    return 0
}

# write_blocks FILE: into the scene, then read it back and compare
write_blocks()
{
    WANT=$(crc "$1")
    LONG=$(size "$SCENE")
    [ -n "$WANT" ] && [ "$(size "$1")" -eq $((COUNT * BLOCK)) ] || return 1
    dd if="$1" of="$SCENE" bs=$BLOCK seek=$FIRST conv=notrunc 2>/dev/null
    sync
    [ "$(size "$SCENE")" -eq "$LONG" ] || return 1
    blocks "$SCENE" "$T.r" || return 1
    [ "$(crc "$T.r")" = "$WANT" ]
}

backup_ok()
{
    [ -f "$BACKUP" ] && [ "$(size "$BACKUP")" -eq $((COUNT * BLOCK)) ] || return 1
    KEPT=$STATE
    state "$BACKUP"
    GOT=$STATE STATE=$KEPT
    [ "$GOT" = stock ]
}

put()
{
    now
    case "$STATE" in
        none) fail "The main menu file of this car is not one we know. Nothing changed." ;;
        unknown) fail "The pictures in the main menu file are not the car's own. Nothing changed." ;;
    esac
    for F in carousel_on.png carousel.png; do
        [ -f "$HERE/$F" ] && [ "$(size "$HERE/$F")" -eq $LEN ] || fail "$F is missing or has the wrong length. Nothing changed."
    done
    if [ "$STATE" = rocket ]; then
        backup_ok || fail "Our picture is there, but the copy of the car's own is missing. Nothing changed."
    fi
    app_rw
    FREE=$(df -k "$LSD_DIR" 2>/dev/null | awk 'NR == 2 { print $4 }')
    case "$FREE" in
        ''|*[!0-9]*) ;;
        *) [ "$FREE" -ge 1024 ] || fail "Less than 1 MB free on the unit. Nothing changed." ;;
    esac
    dd_ok || fail "This unit's dd can't write into a file. Nothing changed."
    if [ "$STATE" = stock ]; then
        cp "$T.now" "$BACKUP" && sync && backup_ok && [ "$(crc "$BACKUP")" = "$(crc "$T.now")" ] ||
            fail "Could not keep a copy of the car's pictures. Nothing changed."
    fi
    # the same blocks, with our two pictures in the place of the car's
    piece "$T.now" "$T.1" 0 $HEAD && piece "$T.now" "$T.2" $((HEAD + LEN)) $GAP &&
        piece "$T.now" "$T.3" $((SECOND + LEN)) $TAIL || fail "Could not read the main menu file. Nothing changed."
    cat "$T.1" "$HERE/carousel_on.png" "$T.2" "$HERE/carousel.png" "$T.3" > "$T.new"
    if write_blocks "$T.new"; then
        now
        if [ "$STATE" = rocket ]; then return 0; fi
    fi
    # not what we wrote: the car's own back at once
    if write_blocks "$BACKUP"; then fail "Writing the picture failed; the car's own is back."; fi
    fail "Writing the picture failed and so did putting the car's back. Send status.txt. Copy: $BACKUP"
}

restore()
{
    now
    case "$STATE" in
        none|unknown)
            if [ -f "$BACKUP" ]; then echo "The main menu file has changed since; left as it is. Copy kept: $BACKUP"; return 1; fi
            return 0 ;;
        stock)
            if [ -f "$BACKUP" ]; then app_rw; rm -f "$BACKUP"; fi
            return 0 ;;
    esac
    backup_ok || { echo "The copy of the car's pictures is missing; the rocket stays in a picture the car never shows."; return 1; }
    app_rw
    dd_ok || { echo "This unit's dd can't write into a file. Copy kept: $BACKUP"; return 1; }
    if write_blocks "$BACKUP"; then
        now
        if [ "$STATE" = stock ]; then rm -f "$BACKUP"; echo "The car's own pictures are back."; return 0; fi
    fi
    echo "Putting the car's pictures back failed. Copy kept: $BACKUP"
    return 1
}

# the line in our settings file, for the page and the menu software
line()
{
    [ -f "$CONF" ] || fail "not installed ($CONF missing)"
    app_rw
    awk -v v="$1" '/^MAIN_MENU_ITEM=/ { next } { print } END { print "MAIN_MENU_ITEM=" v }' "$CONF" > "$CONF.mset_new" &&
        grep "^MAIN_MENU_ITEM=$1\$" "$CONF.mset_new" > /dev/null && sync && mv -f "$CONF.mset_new" "$CONF" ||
        fail "could not write $CONF"
    sync
}

case "$1 $2" in
    "MAIN_MENU_ITEM 1")
        [ -f "$CONF" ] || fail "not installed ($CONF missing)"
        put
        line 1
        echo "On after a restart of the unit." ;;
    "MAIN_MENU_ITEM 0")
        line 0
        # the item is off either way; a picture that can't go back is one the car never shows
        restore || :
        echo "Off after a restart of the unit." ;;
    "restore ") restore || exit 1 ;;
    "check ")
        now
        echo "main menu pictures: $STATE"
        if [ -f "$BACKUP" ]; then echo "copy of the car's own: $BACKUP"; fi ;;
    *) echo "usage: carousel.sh MAIN_MENU_ITEM 1|0 | restore | check"; exit 2 ;;
esac
exit 0
