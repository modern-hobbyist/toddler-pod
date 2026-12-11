#!/system/bin/sh
# Runs from boot to shutdown (started by init.usb.rc in the patched boot partition, see patch_boot.py).
# Opens screens that ordinary apps may not open, when Toddler Pod asks by creating a request file in
# its own files folder. Currently: "open-usb" = Android's "USB connected" screen (USB storage).

REQ=/data/data/app.toddlerpod/files
while true; do
    if [ -f $REQ/open-usb ]; then
        rm $REQ/open-usb
        am start -n com.android.systemui/.usb.UsbStorageActivity > /dev/null 2>&1
    fi
    sleep 1
done
