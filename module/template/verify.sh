TMPDIR_FOR_VERIFY="$TMPDIR/.vunzip"
mkdir "$TMPDIR_FOR_VERIFY"

abort_verify() {
  ui_print "*********************************************************"
  ui_print "! $1"
  ui_print "! This zip may be corrupted, please try downloading again"
  abort    "*********************************************************"
}

# extract <zip> <file> <target dir> <junk paths>
extract() {
  zip=$1
  file=$2
  dir=$3
  junk_paths=$4
  [ -z "$junk_paths" ] && junk_paths=false
  opts="-o"
  [ $junk_paths = true ] && opts="-oj"

  file_path=""
  hash_path=""
  if [ $junk_paths = true ]; then
    file_path="$dir/$(basename "$file")"
    hash_path="$TMPDIR_FOR_VERIFY/$(basename "$file").sha256"
  else
    file_path="$dir/$file"
    hash_path="$TMPDIR_FOR_VERIFY/$file.sha256"
  fi

  unzip $opts "$zip" "$file" -d "$dir" >&2
  [ -f "$file_path" ] || abort_verify "$file not exists"

  unzip $opts "$zip" "$file.sha256" -d "$TMPDIR_FOR_VERIFY" >&2
  [ -f "$hash_path" ] || abort_verify "$file.sha256 not exists"

  (echo "$(cat "$hash_path")  $file_path" | sha256sum -c -s -) || abort_verify "Failed to verify $file"
  ui_print "- Verified $file" >&1
}

# Compare the installed ABI selection, including downstream files that are not in this template.
runtime_manifest() (
  set -o pipefail
  [ -d "$1" ] && [ ! -L "$1" ] && cd "$1" || exit 1
  [ -d webroot ] && [ ! -L webroot ] && [ -s webroot/index.html ] || exit 1
  [ -f module.prop ] && [ -d zygisk ] || exit 1

  # KernelSU uses BusyBox ash. Keep file names NUL-delimited, including those with newlines.
  find . -path ./webroot -prune -o -print0 | LC_ALL=C sort -z |
    while IFS= read -r -d '' entry; do
      [ ! -L "$entry" ] || exit 1
      # KernelSU removes the installer after sourcing it.
      [ "$entry" = ./customize.sh ] && [ "$1" = "$MODPATH" ] && continue
      printf '%s\0' "$entry" || exit 1
      stat -c '%f:%u:%g' "$entry" || exit 1
      [ -d "$entry" ] && continue
      [ -f "$entry" ] || exit 1
      if [ "$entry" = ./module.prop ]; then
        sed '/^version=/d; /^versionCode=/d; /^updateJson=/d' "$entry" | sha256sum || exit 1
      else
        sha256sum < "$entry" || exit 1
      fi
    done
)

prepare_hot_install() (
  [ "${KSU:-}" = true ] && [ "${KSU_HAS_HOT_INSTALL:-}" = true ] && [ "$BOOTMODE" = true ] || exit 1
  [ -n "${NVBASE:-}" ] && [ -n "${MODID:-}" ] && [ "$MODPATH" = "$NVBASE/modules_update/$MODID" ] || exit 1
  live_dir="$NVBASE/modules/$MODID"
  for marker in update disable remove; do
    [ ! -e "$live_dir/$marker" ] || exit 1
  done

  runtime_manifest "$live_dir" > "$TMPDIR/live.manifest" || exit 1
  runtime_manifest "$MODPATH" > "$TMPDIR/staged.manifest" || exit 1
  [ -s "$TMPDIR/live.manifest" ] || exit 1
  cmp -s "$TMPDIR/live.manifest" "$TMPDIR/staged.manifest" || exit 1

  # Zygisk may relabel libraries at boot. A hot install replaces their inodes without rebooting.
  for lib in "$MODPATH"/zygisk/*.so; do
    [ -s "$lib" ] && chcon --reference="$live_dir/zygisk/${lib##*/}" "$lib" || exit 1
  done
)

file="META-INF/com/google/android/update-binary"
file_path="$TMPDIR_FOR_VERIFY/$file"
hash_path="$file_path.sha256"
unzip -o "$ZIPFILE" "META-INF/com/google/android/*" -d "$TMPDIR_FOR_VERIFY" >&2
[ -f "$file_path" ] || abort_verify "$file not exists"
if [ -f "$hash_path" ]; then
  (echo "$(cat "$hash_path")  $file_path" | sha256sum -c -s -) || abort_verify "Failed to verify $file"
  ui_print "- Verified $file" >&1
else
  ui_print "- Download from Magisk app"
fi
