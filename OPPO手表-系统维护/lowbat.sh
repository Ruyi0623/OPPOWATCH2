#!/system/bin/sh
# Low-battery guard for OPPO OW20W2 (Android 8.1).
#
# Why: this watch tends to run down to 1% and then hard-cut power. When that
# happens the ext4 /data mount (noauto_da_alloc) can lose in-flight writes,
# which shows up as lost settings / app data and as a boot that hangs at the
# second screen or at the watchface. A controlled poweroff at ~5% with a
# sync() first avoids the hard cut.
#
# Installed by /system/etc/init/lowbat.rc, runs as root, started at late_start.

BAT=/sys/class/power_supply/battery
LOG=/data/local/tmp/lowbat.log
N=0

log() { echo "$(date '+%m-%d %H:%M:%S') $*" >> "$LOG"; }

# true when any charger is connected (even if charging is paused)
powered() {
  for n in ac usb dc wireless pc_port; do
    [ "$(cat /sys/class/power_supply/$n/online 2>/dev/null)" = "1" ] && return 0
  done
  case "$(cat "$BAT/status" 2>/dev/null)" in
    Charging|Full) return 0 ;;
  esac
  return 1
}

log "lowbat start (pid $$)"
while [ "$(getprop sys.boot_completed)" != "1" ]; do sleep 5; done
log "boot completed, monitoring"

while true; do
  cap=$(cat "$BAT/capacity" 2>/dev/null)
  case "$cap" in
    ''|*[!0-9]*) sleep 30; continue ;;
  esac

  if [ "$cap" -le 5 ] && ! powered; then
    N=$((N + 1))
    log "low battery cap=$cap status=$(cat "$BAT/status" 2>/dev/null) (${N}/3)"
    if [ "$N" -ge 3 ]; then
      log "controlled poweroff at cap=$cap to protect /data"
      sync
      sync
      reboot -p
      sleep 30
      N=0
    fi
  else
    N=0
  fi

  sleep 60
done
