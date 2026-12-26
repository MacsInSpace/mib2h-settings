#!/bin/sh
# mib-settings (Audi A6/A7 C7.5): "Add-on settings" in the main menu, on or off (mainmenu_on.sh / mainmenu_off.sh run this).
# Usage: mainmenu.sh on | off
# The same setting as "This menu > Item in the main menu" on the page, written by the same setter (mset.sh: check,
# back up, write, read back) and carousel.sh, which also puts the rocket in and out. Read when the main menu is built, so it counts after a restart.
PATH=/proc/boot:/bin:/usr/bin:/usr/sbin:/sbin:/mnt/app/armle/bin:/mnt/app/armle/sbin:/mnt/app/armle/usr/bin:/mnt/app/armle/usr/sbin:$PATH
export PATH
case "$0" in
    /*) HERE=${0%/*} ;;
    *)  HERE=$(pwd)/${0%/*} ;;
esac
HERE=$(cd "$HERE" && pwd)
RESULT="$HERE/mainmenu_result.txt"
DIR=${MSET_TEST_APP:-/mnt/app}/eso/hmi/lsd/mibsettings
case "$1" in
    on) WANT=1 ;;
    off) WANT=0 ;;
    *) echo "usage: mainmenu.sh on | off"; exit 2 ;;
esac
if [ -z "${MSET_TEST_APP:-}" ] && [ ! -w "$HERE" ]; then mount -uw "${HERE%/*}" 2>/dev/null; fi
echo "mib-settings main menu item $1  $(date 2>/dev/null)" > "$RESULT"
if [ ! -f "$DIR/mset.sh" ]; then
    echo "FAILED: not installed ($DIR/mset.sh missing). Nothing changed." >> "$RESULT"
    cat "$RESULT"
    exit 1
fi
sh "$DIR/mset.sh" set mib-settings-c75 MAIN_MENU_ITEM $WANT >> "$RESULT" 2>&1
RC=$?
if [ $RC -eq 0 ]; then
    echo "MSET_MAINMENU_OK $1" >> "$RESULT"
    echo "Restart the unit for it to take effect." >> "$RESULT"
fi
cat "$RESULT"
exit $RC
