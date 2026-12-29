#!/bin/sh
# Host test of the Audi A6/A7 C7.5 card (build/sd_audi_old) against one car's real lsd.sh, under the unit's shell:
#   docker run --rm --platform linux/amd64 -v "$PWD":/w:ro -v <dir with that car's lsd.sh, jars/ and content.kzb>:/lsd:ro \
#       [-v <mib-cluster-map's scripts folder>:/cm:ro] mib-unit-sim:3 /bin/unit-ksh /w/tests/test_audi_old_sd.sh <train>
# /lsd holds firmware files, never committed.
SH=${SH:-/bin/unit-ksh}
[ -x "$SH" ] || SH=sh
SRC=$(cd "$(dirname "$0")/.." && pwd)
TRAIN=$1 JARNAME=MibSettings.jar
T=/tmp/audioldsd.$$
PASS=0 FAILS=0
ok()  { PASS=$((PASS + 1)); }
bad() { FAILS=$((FAILS + 1)); echo "FAIL: $*"; }
D="$T/app/eso/hmi/lsd"
U="$D/jars/MibSettings.jar"
P="$T/card/MibSettings"
B="$D/lsd.sh.before_MibSettings"
E="$T/app/eso/hmi/engdefs/mib-settings.esd"
R="$P/update_result.txt"
K="$T/app/eso/content.kzb"
C="$D/mibsettings/mib-settings.conf"
O="$D/mibsettings.carousel_before"
setup()
{
    rm -rf "$T"; mkdir -p "$D/jars" "$T/app/eso/hmi/engdefs" "$T/card"
    cp /lsd/content.kzb "$K"
    # the settings files name /mnt/app
    rm -f /mnt/app; ln -s "$T/app" /mnt/app
    cp /lsd/lsd.sh "$D/lsd.sh"; chmod 777 "$D/lsd.sh"; cp /lsd/jars/* "$D/jars/"
    cp -r "$SRC/build/sd_audi_old/." "$T/card/"; chmod -R u+w "$T"
    echo "Current train = '${1:-$TRAIN}'" > "$T/version.txt"
    (cd "$T/app" && find . -type f -exec cksum {} \;) > "$T/before"
}
again() { (cd "$T/app" && find . -type f -exec cksum {} \;) > "$T/before"; }
# The six lines mib-cluster-map 1.2.24 has in this lsd.sh, as reported from a car (K3663, December 2026)
clustermap()
{
    awk '$0 == "BOOTCLASSPATH=\"$BOOTCLASSPATH:$LSD_DIR/lsd.jxe\"" {
            n = split("NavActiveIgnore ClusterMapWheelZoom ClusterMapStart ClusterMapSpeed ClusterMapAaTouch ClusterMapSoftkeys", a, " ")
            for (i = 1; i <= n; i++) print "BOOTCLASSPATH=\"$BOOTCLASSPATH:/eso/hmi/lsd/jars/" a[i] ".jar\"" }
         { print }' /lsd/lsd.sh > "$D/lsd.sh"
    again
}
# The class path the car would start with: lsd.sh's own lines, run with /eso being this copy
classpath()
{
    rm -f /eso; ln -s "$T/app/eso" /eso
    { grep '^export LSD_DIR=' "$D/lsd.sh"; grep 'BOOTCLASSPATH=' "$D/lsd.sh" | grep -v '^#'; echo 'echo "$BOOTCLASSPATH"'; } > "$T/cp.sh"
    BOOTCLASSPATH= $SH "$T/cp.sh" | awk '{ n = split($0, p, ":"); for (i = 1; i <= n; i++) if (p[i] != "") print p[i] }'
}
loads() { classpath | awk '/MibSettings.jar$/ { a = NR; n++ } $0 == "/ifs/lsd.jxe" { b = NR } END { exit (n == 1 && b && a == b - 1) ? 0 : 1 }'; }
# the image has no sort/cmp/diff, like the unit: lists are compared as sets, files by checksum (image only)
same_set()
{
    awk 'NR == FNR { a[$0] = 1; n++; next }
         { if (!($0 in a)) { d = 1; print "differs: " $0 } m++ }
         END { if (d || m != n || n == 0) exit 1 }' "$1" "$2"
}
same() { [ "$(cksum < "$1")" = "$(cksum < "$2")" ]; }
files() { (cd "$T/app" && find . -type f -exec cksum {} \;) > "$T/now"; }
stock() { files; same_set "$T/before" "$T/now"; }
run() { MSET_TEST_APP="$T/app" MSET_TEST_VERSION="$T/version.txt" $SH "$P/$1" $2 > "$T/out" 2>&1; }
swdl() { MSET_TEST_APP="$T/app" MSET_TEST_VERSION="$T/version.txt" $SH "$P/final/update_run.sh" "$T/card" HW medium > "$T/out" 2>&1; }

# programs these units don't have (the image has some of them, so only this would notice)
setup
grep -vE '^[[:space:]]*#' "$P"/*.sh "$P"/final/*.sh | grep -wE 'cksum|cmp|diff|sort|digest|printf|cut|md5|sha1sum|stat|which' > "$T/out" && { bad "program the unit lacks"; cat "$T/out"; } || ok

run install.sh; [ $? -eq 0 ] && grep -q '^MSET_INSTALL_OK' "$T/out" && ok || { bad install; cat "$T/out"; }
same "$P/$JARNAME" "$U" && ok || bad "this car's jar, byte for byte"
loads && ok || { bad "the car's class path has our jar once, right before lsd.jxe"; classpath; }
grep -v '# mib-settings$' "$D/lsd.sh" > "$T/rest"; same "$T/rest" /lsd/lsd.sh && ok || bad "one line added to lsd.sh, nothing else changed"
[ -x "$D/lsd.sh" ] && ok || bad "lsd.sh can be run"
same "$B" /lsd/lsd.sh && ok || bad "backup of lsd.sh"
rm "$U"; classpath | grep -q MibSettings && bad "without the jar the line must do nothing" || ok
cp "$P/$JARNAME" "$U"
[ ! -f "$U.mset_new" ] && [ ! -f "$D/lsd.sh.mset_new" ] && ok || bad "no temporary file left"
[ -f "$D/mibsettings/apps/mib-cluster-map.msd" ] && [ -f "$D/mibsettings/apps/mib-cluster-map.idx" ] && [ -x "$D/mibsettings/mset.sh" ] && ok || bad "settings list and setter"
grep -q "\"$P/status.sh\"" "$E" && ! grep -q '/fs/sda0' "$E" && ok || bad "menu screen points at this card"
files; cp "$T/now" "$T/once"
run install.sh; [ $? -eq 0 ] && files && same_set "$T/once" "$T/now" && ok || bad "install twice = once"
run page.sh off; [ $? -eq 0 ] && [ -f "$D/mibsettings/OFF" ] && grep -q 'Setup MMI list stays factory' "$T/out" && ok || bad "page off"
run install.sh; [ -f "$D/mibsettings/OFF" ] && ok || bad "a reinstall keeps page off"
run page.sh on; [ $? -eq 0 ] && [ ! -f "$D/mibsettings/OFF" ] && ok || bad "page on"
run status.sh; grep -q 'page: on' "$P/status.txt" && grep -q "MibSettings.jar" "$P/status.txt" && ok || bad "status"
run uninstall.sh; [ $? -eq 0 ] && stock && ok || { bad "uninstall gives back exactly the files from before"; }
run uninstall.sh; [ $? -eq 0 ] && stock && ok || bad "uninstall twice"

# refusals: nothing written
for t in MHI2_ER_VWG13_P4521 MHI2_ER_AU37x_P5089 "${TRAIN}0"; do
    setup "$t"; run install.sh; [ $? -ne 0 ] && stock && ok || bad "$t must be refused"
done
setup "${TRAIN}_2"; run install.sh; [ $? -eq 0 ] && ok || bad "train with a variant number"
setup; rm "$P/$JARNAME"; run install.sh; [ $? -ne 0 ] && stock && ok || bad "missing jar"
setup; grep -v 'LSD_DIR/lsd.jxe"$' /lsd/lsd.sh > "$D/lsd.sh"; again
run install.sh; [ $? -ne 0 ] && stock && ok || bad "lsd.sh without the lsd.jxe line"
setup; sed 's/-Xbootclasspath:/-Xbootclasspath\/p:/' /lsd/lsd.sh > "$D/lsd.sh"; again
run install.sh; [ $? -ne 0 ] && stock && ok || bad "other lsd.sh layout"
setup; echo 'xx de/audi/tghu/settings/hmi/Activator.class xx' > "$D/jars/Other.jar"; again
run install.sh; [ $? -ne 0 ] && stock && grep -q 'Other.jar' "$T/out" && ok || bad "another mod on the same screen"

# beside mib-cluster-map: its lines stay, in place, and both can go in either order
setup; clustermap; cp "$D/lsd.sh" "$T/cm.sh"
run install.sh; [ $? -eq 0 ] && loads && ok || { bad "install beside mib-cluster-map"; cat "$T/out"; }
grep -v '# mib-settings$' "$D/lsd.sh" > "$T/rest"; same "$T/rest" "$T/cm.sh" && ok || bad "mib-cluster-map's lines unchanged"
grep -v ClusterMapSpeed "$D/lsd.sh" > "$T/x"; cat "$T/x" > "$D/lsd.sh"; grep -v ClusterMapSpeed "$T/cm.sh" > "$T/cm2.sh"
run uninstall.sh; [ $? -eq 0 ] && same "$D/lsd.sh" "$T/cm2.sh" && [ -f "$B" ] && ok || bad "uninstall after mib-cluster-map took a line out: backup kept, only our line gone"
run install.sh; [ $? -eq 0 ] && loads && same "$B" "$T/cm.sh" && ok || bad "install again keeps the first backup"
if [ -f /cm/lsd_jar.sh ]; then
    # mib-cluster-map's own script, on an lsd.sh that has our line
    setup; run install.sh; echo x > "$T/Test.jar"
    LSD_JAR_TEST_APP="$T/app" $SH /cm/lsd_jar.sh add Test.jar "$T/Test.jar" > "$T/out" 2>&1 && classpath | grep -q Test.jar && loads_any=1 || loads_any=0
    [ $loads_any -eq 1 ] && classpath | grep -q MibSettings.jar && ok || { bad "mib-cluster-map adds a jar after us"; cat "$T/out"; }
    LSD_JAR_TEST_APP="$T/app" $SH /cm/lsd_jar.sh remove Test.jar > "$T/out" 2>&1 && loads && ok || { bad "and takes it out again"; cat "$T/out"; }
    run uninstall.sh; [ $? -eq 0 ] && same "$D/lsd.sh" /lsd/lsd.sh && ok || bad "then we go"
    case "`ls -l "$D/lsd.sh"`" in -rwxrwxrwx*) ok ;; *) bad "lsd.sh has another mode than before: `ls -l "$D/lsd.sh"`" ;; esac
else
    bad "mib-cluster-map's scripts are not mounted at /cm"
fi

# a page from an earlier test card is replaced, with its definition, and stays one line in lsd.sh
setup; clustermap; run install.sh; I="$D/mibsettings/apps/mib-cluster-map"
echo old > "$U"; echo old > "$I.msd"; echo old > "$I.idx"
run install.sh; [ $? -eq 0 ] && same "$P/$JARNAME" "$U" && same "$P/apps/mib-cluster-map.msd" "$I.msd" &&
    same "$P/apps/mib-cluster-map.idx" "$I.idx" && loads && ok || { bad "installing over an older page"; cat "$T/out"; }
# software update route
setup; swdl
grep -q 'Mode: install' "$R" && grep -q '^MSET_INSTALL_OK' "$R" && ok || { bad "update installs"; cat "$R"; }
[ ! -f "$T/card/Swdlautorun.txt" ] && [ -f "$T/card/_Swdlautorun.txt" ] && ok || bad "autorun off afterwards"
files; cp "$T/now" "$T/once"; touch "$P/CHECK.txt"; swdl
grep -q 'Mode: check' "$R" && files && same_set "$T/once" "$T/now" && ok || bad "CHECK changes nothing"
rm "$P/CHECK.txt"; touch "$P/UNINSTALL.txt"; swdl
grep -q '^MSET_UNINSTALL_OK' "$R" && stock && ok || bad "update uninstalls"

# the main menu item and its picture in the 3D scene file
conf() { [ "$(grep '^MAIN_MENU_ITEM=' "$C")" = "MAIN_MENU_ITEM=$1" ]; }
picture() { MSET_TEST_APP="$T/app" $SH "$P/carousel.sh" check | grep -q ": $1\$"; }
lean() { [ -z "$(ls "$D"/*.dd_probe "$C.mset_new" /tmp/mset_carousel.* 2>/dev/null)" ]; }
setup; run install.sh
conf 0 && same "$K" /lsd/content.kzb && ok || bad "off after the install, scene file untouched"
case "$TRAIN" in MHI2_CN_*)
    run mainmenu_on.sh; [ $? -ne 0 ] && conf 0 && same "$K" /lsd/content.kzb && ok || { bad "China: the car uses that picture itself"; cat "$T/out"; } ;;
*)
    picture stock && ok || bad "the car's own pictures are known"
    run mainmenu_on.sh; [ $? -eq 0 ] && grep -q '^MSET_MAINMENU_OK on' "$T/out" && conf 1 && picture rocket && lean && ok || { bad "main menu item on"; cat "$T/out"; }
    # exactly the two pictures, nothing else in 50 MB
    [ "$(wc -c < "$K")" -eq "$(wc -c < /lsd/content.kzb)" ] && ok || bad "length of the scene file"
    case "$(wc -c < "$K")" in *53066629) A=42642737 ;; *48350446) A=37874436 ;; *47515914) A=37098812 ;; *) A=37870983 ;; esac
    dd if="$K" of="$T/a" bs=1 skip=$A count=18518 2>/dev/null; dd if="$K" of="$T/b" bs=1 skip=$((A + 18522)) count=18518 2>/dev/null
    same "$T/a" "$P/carousel_on.png" && same "$T/b" "$P/carousel.png" && ok || bad "our two pictures, each in its place"
    cp "$K" "$T/k"
    dd if=/lsd/content.kzb of="$T/k" bs=1 skip=$A seek=$A count=18518 conv=notrunc 2>/dev/null
    dd if=/lsd/content.kzb of="$T/k" bs=1 skip=$((A + 18522)) seek=$((A + 18522)) count=18518 conv=notrunc 2>/dev/null
    same "$T/k" /lsd/content.kzb && ok || bad "nothing but the two pictures changed"
    run status.sh; grep -q '^MAIN_MENU_ITEM=1' "$P/status.txt" && grep -q 'main menu pictures: rocket' "$P/status.txt" && ok || bad "status shows the main menu item"
    run install.sh; [ $? -eq 0 ] && conf 1 && picture rocket && ok || bad "a reinstall keeps it on"
    run mainmenu_on.sh; [ $? -eq 0 ] && picture rocket && ok || bad "on twice"
    run mainmenu_off.sh; [ $? -eq 0 ] && conf 0 && same "$K" /lsd/content.kzb && [ ! -f "$O" ] && lean && ok || { bad "off: the car's own file again"; cat "$T/out"; }
    # the way the page saves it
    MSET_TEST_APP="$T/app" $SH "$D/mibsettings/mset.sh" set mib-settings-c75 MAIN_MENU_ITEM 1 > "$T/out" 2>&1; [ $? -eq 0 ] && conf 1 && picture rocket && ok || { bad "on from the page"; cat "$T/out"; }
    # a picture of an earlier version of ours is replaced
    sed 's/own drawing/OWN drawing/' "$P/carousel.png" > "$T/v0"; dd if="$T/v0" of="$K" bs=1 seek=$((A + 18522)) conv=notrunc 2>/dev/null
    MSET_TEST_APP="$T/app" $SH "$D/mibsettings/carousel.sh" MAIN_MENU_ITEM 1 > "$T/out" 2>&1; dd if="$K" of="$T/b" bs=1 skip=$((A + 18522)) count=18518 2>/dev/null
    same "$T/b" "$P/carousel.png" && ok || { bad "newer picture over an older one"; cat "$T/out"; }
    run uninstall.sh; [ $? -eq 0 ] && stock && lean && ok || { bad "uninstall with the item on gives back exactly the files from before"; cat "$T/out"; }

    # refusals: the scene file stays as it is and the item off
    setup; run install.sh; echo x >> "$K"; cp "$K" "$T/k"
    run mainmenu_on.sh; [ $? -ne 0 ] && conf 0 && same "$K" "$T/k" && [ ! -f "$O" ] && ok || { bad "a scene file of another length"; cat "$T/out"; }
    setup; run install.sh; echo XXXX | dd of="$K" bs=1 seek=$((A + 9000)) count=4 conv=notrunc 2>/dev/null; cp "$K" "$T/k"
    run mainmenu_on.sh; [ $? -ne 0 ] && grep -q "not the car's own" "$T/out" && conf 0 && same "$K" "$T/k" && [ ! -f "$O" ] && ok || { bad "other pictures in the scene file"; cat "$T/out"; }
    # a dd that cuts the file off is found out on the small file
    setup; run install.sh; sed 's/ conv=notrunc//' "$P/carousel.sh" > "$D/mibsettings/carousel.sh"
    run mainmenu_on.sh; [ $? -ne 0 ] && grep -q "dd can't" "$T/out" && conf 0 && same "$K" /lsd/content.kzb && lean && ok || { bad "a dd without notrunc"; cat "$T/out"; }
    # a write that goes wrong: the car's own back at once
    setup; run install.sh; sed 's/if write_blocks "$T.new"; then/if write_blocks "$T.new" \&\& false; then/' "$P/carousel.sh" > "$D/mibsettings/carousel.sh"
    run mainmenu_on.sh; [ $? -ne 0 ] && grep -q "own is back" "$T/out" && conf 0 && same "$K" /lsd/content.kzb && ok || { bad "failed write"; cat "$T/out"; }
    # the car got a new file since (dealer update): left alone, whatever it is
    setup; run install.sh; run mainmenu_on.sh; cp /lsd/content.kzb "$K"
    run uninstall.sh; [ $? -eq 0 ] && stock && ok || { bad "uninstall after an update of the car: same file"; cat "$T/out"; }
    setup; run install.sh; run mainmenu_on.sh; echo x >> "$K"; cp "$K" "$T/k"
    run uninstall.sh; [ $? -eq 0 ] && same "$K" "$T/k" && [ -f "$O" ] && grep -q 'Copy kept' "$T/out" && [ ! -d "$D/mibsettings" ] && same "$D/lsd.sh" /lsd/lsd.sh && ok || { bad "uninstall after an update of the car: other file"; cat "$T/out"; } ;;
esac
setup; echo 'xx de/audi/tghu/system/hmi/Activator.class xx' > "$D/jars/Other.jar"; again
run install.sh; [ $? -ne 0 ] && stock && grep -q 'main menu' "$T/out" && ok || bad "another mod on the main menu"
rm -rf "$T"
rm -f /eso /mnt/app
echo "audi c7.5 sd $TRAIN: $PASS passed, $FAILS failed"
[ $FAILS -eq 0 ]
