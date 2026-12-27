# mib-settings' own settings on Audi (A3, A4, A5, Q2, Q5, Q7, TT, R8). On the Audi card only.
# install.sh makes the settings file, with everything off, when it isn't there yet.

app mib-settings-audi
    title    "This menu"
    version  "1.0"
    store    kv "/mnt/app/eso/hmi/lsd/mibsettings/mib-settings.conf"
    remount  "/mnt/app"

switch MAIN_MENU_ITEM
    label    "Item in the main menu"
    help     "Add-on settings in MENU, after Settings. Still being tested."
    on       1
    off      0
    default  0
    apply    reboot
