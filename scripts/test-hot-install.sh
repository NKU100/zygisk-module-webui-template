#!/usr/bin/env bash
# Run the packaged installer with a temporary KernelSU module tree.
set -eo pipefail
ZIPFILE=$(cd "$(dirname "${1:?Pass the module ZIP}")" && pwd)/$(basename "$1")
NVBASE=$(mktemp -d "${TMPDIR:-/tmp}/ksu-hot-install.XXXXXX")
trap 'rm -rf "$NVBASE"' EXIT
TMPDIR="$NVBASE/tmp"
MODID=$(unzip -p "$ZIPFILE" module.prop | sed -n 's/^id=//p')
[[ $MODID =~ ^[a-zA-Z][a-zA-Z0-9._-]*$ ]]
MODPATH="$NVBASE/modules_update/$MODID"
live="$NVBASE/modules/$MODID"
mkdir -p "$NVBASE/modules" "$NVBASE/modules_update"

export BOOTMODE=true KSU=true KSU_HAS_HOT_INSTALL=true
export KSU_KERNEL_VER_CODE=0 KSU_VER_CODE=0 ARCH=arm64 API=31
ui_print() { :; }
unzip() { command unzip -q "$@"; }
abort() { echo "$*" >&2; exit 1; }
grep_prop() { sed -n "s/^$1=//p" "$2"; }
getprop() { :; }
which() { return 1; }
set_perm_recursive() { [[ ${fail_permissions:-false} != true ]]; }
chcon() { [[ ${fail_label:-false} != true ]]; }
if [[ $OSTYPE == darwin* ]]; then
  # BSD stat prints the same mode and owner fields with different flags.
  stat() { command stat -f '%p:%u:%g' "$3"; }
fi
sha256sum() {
  if [[ ${1:-} == -c && ${2:-} == -s ]]; then
    command sha256sum -c "$3" >/dev/null
  else
    [[ ${fail_hash:-false} != true ]] || return 1
    command sha256sum "$@"
  fi
}

check_install() (
  rm -rf "$TMPDIR" "$MODPATH"
  mkdir "$TMPDIR" "$MODPATH"
  unzip -oq "$ZIPFILE" module.prop -d "$TMPDIR"
  unzip -oq "$ZIPFILE" customize.sh -d "$MODPATH"
  export MODULE_HOT_INSTALL_REQUEST=${inherited_request:-false}
  # shellcheck disable=SC1091
  . "$MODPATH/customize.sh"
  if [[ ${MODULE_HOT_INSTALL_REQUEST:-false} != "$1" ]]; then
    echo "FAIL: $2 (expected hot install: $1)" >&2
    exit 1
  fi
  echo "PASS: $2"
)

check_install false "first installation"
mv "$MODPATH" "$live"
rm "$live/customize.sh"
printf 'old UI\n' > "$live/webroot/index.html"
sed -e 's/^version=.*/version=old/' -e 's/^versionCode=.*/versionCode=1/' \
  -e '/^updateJson=/d' "$live/module.prop" > "$NVBASE/old.prop"
cp "$NVBASE/old.prop" "$live/module.prop"
check_install true "only WebUI and release metadata changed"

KSU_HAS_HOT_INSTALL=false check_install false "installer lacks hot install"
KSU='' APATCH=true check_install false "APatch"
KSU='' MAGISK_VER_CODE=27000 check_install false "Magisk"
fail_label=true check_install false "cannot preserve library context"
fail_permissions=true check_install false "cannot set permissions"
fail_hash=true check_install false "cannot hash runtime files"
chmod +x "$live/module.prop"
check_install false "changed metadata permissions"
chmod -x "$live/module.prop"
chmod +x "$live/service.sh"
check_install false "changed script permissions"
chmod -x "$live/service.sh"
for marker in update disable remove; do
  touch "$live/$marker"
  inherited_request=true check_install false "pending $marker overrides inherited request"
  rm "$live/$marker"
done

for file in "$live"/zygisk/*.so "$live"/*.sh "$live/sepolicy.rule"; do
  cp -p "$file" "$NVBASE/original"
  printf 'different\n' > "$file"
  check_install false "changed ${file#"$live"/}"
  mv "$NVBASE/original" "$file"
done
mv "$live/service.sh" "$NVBASE/service.sh"
check_install false "new script"
ln -s "$NVBASE/service.sh" "$live/service.sh"
check_install false "linked script with identical bytes"
rm "$live/service.sh"
mv "$NVBASE/service.sh" "$live/service.sh"
touch "$live/zygisk/obsolete.so"
check_install false "removed library"
rm "$live/zygisk/obsolete.so"
printf 'metamodule=1\n' >> "$live/module.prop"
check_install false "non-release property changed"
