# mib-settings' own settings on the Audi A6/A7 C7.5. On that card only.
# install.sh makes the settings file, with everything off, when it isn't there yet.
# The writer also puts our picture into the main menu's file and takes it out again.

app mib-settings-c75
    title    "This menu"
    version  "1.0"
    store    kv "/mnt/app/eso/hmi/lsd/mibsettings/mib-settings.conf"
    remount  "/mnt/app"

switch MAIN_MENU_ITEM
    label    "Item in the main menu"
    help     "Add-on settings in MENU, with a rocket. Still being tested."
    only     MHI2_ER_AU57x_* MHI2_US_AU57x_*
    on       1
    off      0
    default  0
    apply    reboot
    writer   "/mnt/app/eso/hmi/lsd/mibsettings/carousel.sh"
