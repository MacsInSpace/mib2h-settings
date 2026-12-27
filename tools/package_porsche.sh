#!/bin/sh
# Assemble the Porsche PCM (POG24) test SD card: build/sd_porsche/ (copy everything in it to the card's root).
#   tools/package_porsche.sh <dir holding <car>/MibSettings.jar for every car in system/porsche/CARS>
# The scripts are Audi's (same lsd.sh layout), with the names of the screens changed; there is no main menu item.
set -eu
R=$(cd "$(dirname "$0")/.." && pwd)
J=$(cd "$1" && pwd)
S=$R/build/sd_porsche
O=$S/MibSettings
A=$R/system/audi/sd
V=$R/system/vw/sd
P=$R/system/porsche
rm -rf "$S"; mkdir -p "$O/apps" "$O/GEM" "$O/final"
grep -v '^#' "$P/CARS" | while read -r car rest; do
    [ -s "$J/$car/MibSettings.jar" ] || { echo "no jar for $car in $J"; exit 1; }
    cp "$J/$car/MibSettings.jar" "$O/MibSettings-$car.jar"
done
for f in install uninstall status; do
    sed -e 's/mib-settings Audi test build/mib-settings Porsche test build/; s/(Audi test build)/(Porsche test build)/; s/(Audi)/(Porsche)/' \
        -e 's/to the MMI settings menu/to the System settings/; s/open MENU > Settings > MMI settings:/open the System settings:/' \
        -e 's/also replaces the MMI settings screen/also replaces the settings screens/' \
        -e '/^say "Main menu item (a test, off)/d' "$A/$f.sh" > "$O/$f.sh"
done
grep -q 'open the System settings: ' "$O/install.sh" && ! grep -q 'MMI settings\|Main menu item (' "$O/install.sh" || { echo "install.sh changed"; exit 1; }
cp "$P/sd/TRAINS" "$P/sd/README.txt" "$V/page_off.sh" "$V/page_on.sh" "$O/"
sed 's/no Add-on settings tile from the next start/the settings stay factory from the next start/' "$V/page.sh" > "$O/page.sh"
grep -q 'the settings stay factory' "$O/page.sh" || { echo "page.sh changed"; exit 1; }
cp "$V/GEM/mib-settings.esd" "$O/GEM/"
cp "$V/final/finalScript.sh" "$V/final/update_run.sh" "$O/final/"
cp "$R/apps/mib-cluster-map.msd" "$O/apps/"
python3 "$R/tools/msd.py" "$R/apps/mib-cluster-map.msd" "$O/apps" >/dev/null || { echo "msd check failed"; exit 1; }
cp "$R/core/sh/mset.sh" "$O/"
M="$O/to uninstall, move this file up one folder"
mkdir -p "$M"
printf 'While this file (UNINSTALL.txt) is in the MibSettings folder,\r\nthe software update from this card REMOVES mib-settings. Move it back here to install again.\r\n' > "$M/UNINSTALL.txt"
M="$O/to only check, move this file up one folder"
mkdir -p "$M"
printf 'While this file (CHECK.txt) is in the MibSettings folder,\r\nthe software update from this card CHANGES NOTHING: it only writes the status to\r\nupdate_result.txt. Move it back here to install.\r\n' > "$M/CHECK.txt"
: > "$S/Swdlautorun.txt"
bad=$(perl -ne 'if (/\r|[^\x00-\x7F]/) { print "$ARGV\n"; close ARGV }' "$O"/*.sh "$O"/final/*.sh "$O"/GEM/*.esd "$O/TRAINS" | sort -u)
[ -z "$bad" ] || { echo "REJECTED: CR or non-ASCII in: $bad"; exit 1; }
VER="porsche-$(date +%y%m%d%H%M)-$(git -C "$R" rev-parse --short HEAD 2>/dev/null || echo local)"
python3 "$R/tools/make_metainfo.py" "$S" "$VER"
(cd "$O" && shasum -a 256 *.jar *.sh TRAINS apps/*.msd apps/*.idx GEM/*.esd final/*.sh > SHA256SUMS.txt)
echo "$S  ($VER)"
