#!/system/bin/sh
export CLASSPATH=/system/etc/zcode-su/su.dex
exec /system/bin/app_process /system/bin --nice-name=zcodesu zcode.SuDaemon
