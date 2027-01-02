#!/system/bin/sh
# Called at boot without arguments, or with one line rendered by the WebUI.
moddir=${0%/*}
id=${moddir##*/}
base=${moddir%/modules/*}
config=$base/$id/config.json

# WebUI shells can omit the manager's bin directory even when service.sh has it.
PATH="$PATH:$base/ksu/bin:$base/ap/bin"

if command -v ksud >/dev/null 2>&1; then
  export KSU_MODULE="$id"
  manager=ksud
elif command -v apd >/dev/null 2>&1; then
  export AP_MODULE="$id"
  manager=apd
else
  exit 0
fi

publish() {
  current=$("$manager" module config get override.description 2>/dev/null) || current=
  [ "$current" = "$1" ] || "$manager" module config set --temp override.description "$1"
}

# The manager clears temporary overrides on boot. Restore only a summary
# rendered for these exact bytes, without parsing the module's JSON in sh.
if [ "${1:-}" = error ]; then
  publish "$2"
  exit $?
fi
key=missing
if [ -e "$config" ]; then
  key=$(sha256sum <"$config") || exit 1
  key=${key%% *}
fi
cached=$("$manager" module config get webui.description 2>/dev/null) || cached=
case "${1:-}" in
  set) text=$2 ;;
  '')
    case "$cached" in
      "$key "*) text=${cached#* } ;;
      *) exit 0 ;;
    esac
    ;;
  *) exit 1 ;;
esac

publish "$text" || exit 1
if [ "$cached" != "$key $text" ]; then
  "$manager" module config set webui.description "$key $text"
fi
