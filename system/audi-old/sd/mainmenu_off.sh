#!/bin/sh
# mib-settings: green menu > MibSettings > Main menu item off. The work is in mainmenu.sh.
case "$0" in
    /*) D=${0%/*} ;;
    *)  D=$(pwd)/${0%/*} ;;
esac
exec sh "$D/mainmenu.sh" off
