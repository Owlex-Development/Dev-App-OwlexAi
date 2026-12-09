#!/usr/bin/env bash
# Puts proot (the tool that runs the app's Linux environment without root) into the app's
# native libraries, from Termux's package repository, before Gradle builds the APK.
#
# Android only lets an app run programs from its native library folder, and only files
# named lib*.so are installed there, so the files are renamed:
#   libproot.so         the proot program
#   libproot-loader.so  proot's loader, which starts the Linux programs
#   libtalloc.so, libandroid-shmem.so  the libraries proot needs
# proot asks for "libtalloc.so.2" by name; patchelf points it at "libtalloc.so".
#
# Needs: curl, ar, tar with xz, patchelf. Run from the repository root.
set -euo pipefail

REPO="https://packages.termux.dev/apt/termux-main"
OUT="app/src/main/jniLibs/arm64-v8a"
WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT

curl -fsSL "$REPO/dists/stable/main/binary-aarch64/Packages" -o "$WORK/Packages"

# The current .deb of a package, from the repository's index.
deb_of() {
    awk -v pkg="$1" '
        /^Package: / { name = $2 }
        /^Filename: / && name == pkg { print $2; exit }
    ' "$WORK/Packages"
}

extract() {
    local name="$1" file
    file="$(deb_of "$name")"
    [ -n "$file" ] || { echo "Package $name not found in the Termux index" >&2; exit 1; }
    echo "Fetching $file"
    mkdir -p "$WORK/$name"
    curl -fsSL "$REPO/$file" -o "$WORK/$name.deb"
    (cd "$WORK/$name" && ar x "../$name.deb" && tar -xf data.tar.*)
}

extract proot
extract libtalloc
extract libandroid-shmem

PREFIX="data/data/com.termux/files/usr"
mkdir -p "$OUT"
cp "$WORK/proot/$PREFIX/bin/proot" "$OUT/libproot.so"
cp "$WORK/proot/$PREFIX/libexec/proot/loader" "$OUT/libproot-loader.so"
talloc="$(find "$WORK/libtalloc/$PREFIX/lib" -name 'libtalloc.so.*' -type f | head -n 1)"
cp "$talloc" "$OUT/libtalloc.so"
cp "$WORK/libandroid-shmem/$PREFIX/lib/libandroid-shmem.so" "$OUT/libandroid-shmem.so"

patchelf --replace-needed libtalloc.so.2 libtalloc.so "$OUT/libproot.so"
patchelf --set-soname libtalloc.so "$OUT/libtalloc.so"
for f in libproot.so libtalloc.so libandroid-shmem.so; do patchelf --remove-rpath "$OUT/$f" || true; done
chmod 755 "$OUT"/libproot.so "$OUT"/libproot-loader.so

# Every library they need must be Android's own or one shipped here.
for f in libproot.so libtalloc.so libandroid-shmem.so; do
    needed="$(readelf -d "$OUT/$f" | sed -n 's/.*Shared library: \[\(.*\)\]/\1/p')"
    echo "$f needs: $(echo $needed)"
    for lib in $needed; do
        case "$lib" in
            libc.so|libdl.so|libm.so|liblog.so|libtalloc.so|libandroid-shmem.so) ;;
            *) echo "$f needs $lib, which the app does not ship" >&2; exit 1 ;;
        esac
    done
done
ls -la "$OUT"
