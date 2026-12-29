#!/system/bin/sh
mkdir -p /data/adb/zmod/log
echo "service $(date) boot_completed=$(getprop sys.boot_completed)" >> /data/adb/zmod/log/demo.log
