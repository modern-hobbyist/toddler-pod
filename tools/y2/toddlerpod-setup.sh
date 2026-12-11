#!/system/bin/sh
# Runs once at every boot (started by init.usb.rc in the patched boot partition, see patch_boot.py).
# Installs or updates Toddler Pod from ToddlerPod/toddlerpod.apk on the player's storage, then makes
# it the home screen by switching off the stock launcher's two screens. Log: /data/local/tmp/toddlerpod-setup.log

LOG=/data/local/tmp/toddlerpod-setup.log
STATE=/data/local/tmp/toddlerpod-apk.md5
echo "--- boot $(date)" >> $LOG

# Storage mounts a little after boot completes.
APK=
i=0
while [ $i -lt 30 ]; do
    for r in /storage/sdcard0 /storage/sdcard1; do
        if [ -f "$r/ToddlerPod/toddlerpod.apk" ]; then APK="$r/ToddlerPod/toddlerpod.apk"; break 2; fi
    done
    i=$((i + 1))
    sleep 2
done

if [ -n "$APK" ]; then
    SUM=$(md5 "$APK")
    if [ "$SUM" != "$(cat $STATE 2>/dev/null)" ]; then
        echo "installing $APK" >> $LOG
        cp "$APK" /data/local/tmp/toddlerpod.apk
        chmod 644 /data/local/tmp/toddlerpod.apk
        if pm install -r /data/local/tmp/toddlerpod.apk >> $LOG 2>&1; then echo "$SUM" > $STATE; fi
        rm /data/local/tmp/toddlerpod.apk
    fi
else
    echo "no ToddlerPod/toddlerpod.apk on storage" >> $LOG
fi

case "$(pm path app.toddlerpod 2>/dev/null)" in
    package:*)
        pm disable com.innioasis.y2/com.innioasis.y1.activity.SplashActivity >> $LOG 2>&1
        pm disable com.innioasis.y2/com.innioasis.y1.activity.MainActivity >> $LOG 2>&1
        am start -a android.intent.action.MAIN -c android.intent.category.HOME >> $LOG 2>&1
        ;;
    *) echo "Toddler Pod not installed; stock home screen left alone" >> $LOG ;;
esac
