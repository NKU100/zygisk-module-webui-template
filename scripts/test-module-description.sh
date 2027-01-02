#!/usr/bin/env bash
# Exercise the installed description helper without using a device or a privileged shell.
set -eu
root=$(mktemp -d "${TMPDIR:-/tmp}/module-description.XXXXXXXX")
trap 'rm -rf "$root"' EXIT
id=sample_test
mod="$root/modules/$id"
mkdir -p "$mod" "$root/$id" "$root/bin"
if [[ $# -gt 0 ]]; then
  unzip -oq "$1" 'service.sh' 'description.sh' -d "$mod"
else
  cp module/template/{service,description}.sh "$mod/"
fi
export PATH="$root/bin:$PATH" state="$root"
cat >"$root/manager" <<'MANAGER'
#!/bin/sh
set -eu
case "${0##*/}" in
  ksud) test "$KSU_MODULE" = sample_test ;;
  apd) test "$AP_MODULE" = sample_test ;;
esac
test "$1 $2" = 'module config'
shift 2
if [ "$1" = get ]; then
  cat "$state/$2"
  exit
fi
test "$1" = set
shift
if [ "$1" = --temp ]; then
  shift
  test "$1" = override.description
else
  test "$1" != override.description
fi
test "$#" = 2
printf '%s\n' "$1" >>"$state/writes"
printf '%s' "$2" >"$state/$1"
MANAGER
chmod +x "$root/manager"
summary="Target's count: 2"
for manager in ksud apd; do
  bin="$root/bin"
  if [[ $manager == apd ]]; then
    # The APatch WebUI's shell lacks the manager bin directory in PATH.
    bin="$root/ap/bin"
    mkdir -p "$bin"
  fi
  ln -s "$root/manager" "$bin/$manager"
  printf '%s' '{"targetPackages":["a","b"]}' >"$root/$id/config.json"
  printf '%s\n' "$(sha256sum <"$root/$id/config.json" | cut -d' ' -f1) $summary" >"$root/webui.description"
  sh "$mod/service.sh"
  test "$(cat "$root/override.description")" = "$summary"
  rm "$root/override.description"
  sh "$mod/description.sh" set "$summary"
  test "$(cat "$root/override.description")" = "$summary"
  rm "$root/override.description"
  sh "$mod/service.sh"
  test "$(cat "$root/override.description")" = "$summary"
  rm "$root/override.description"
  printf '%s' '{"enabled":false}' >"$root/$id/config.json"
  sh "$mod/service.sh"
  test ! -e "$root/override.description"
  sh "$mod/description.sh" error 'Read error'
  test "$(cat "$root/override.description")" = 'Read error'
  rm "$root/override.description"
  sh "$mod/service.sh"
  test ! -e "$root/override.description"
  rm "$root/$id/config.json" "$root/webui.description"
  sh "$mod/service.sh"
  test ! -e "$root/override.description"
  sh "$mod/description.sh" set '[✅Enabled, Targets: 0] A sample module for Zygisk.'
  test -s "$root/override.description"
  : >"$root/writes"
  sh "$mod/description.sh" set '[✅Enabled, Targets: 0] A sample module for Zygisk.'
  test ! -s "$root/writes" || { echo 'FAIL: reopening unchanged WebUI rewrote the manager description'; exit 1; }

  translated='[✅已启用，目标应用：0] Zygisk 示例模块。'
  sh "$mod/description.sh" set "$translated"
  test "$(cat "$root/override.description")" = "$translated"
  : >"$root/writes"
  printf '%s' '{"enableBlur":false}' >"$root/$id/config.json"
  sh "$mod/description.sh" set "$translated"
  test "$(cat "$root/writes")" = 'webui.description'
  rm "$root/override.description"
  sh "$mod/service.sh"
  test "$(cat "$root/override.description")" = "$translated"
  sh "$mod/description.sh" error '读取失败'
  sh "$mod/description.sh" set "$translated"
  test "$(cat "$root/override.description")" = "$translated"
  rm "$bin/$manager" "$root/override.description" "$root/webui.description"
  echo "PASS: $manager temporary override and boot validation"
done
sh "$mod/description.sh" set "$summary"
sh "$mod/service.sh"
test ! -e "$root/override.description"
echo 'PASS: no supported manager'
