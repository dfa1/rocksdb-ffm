#!/usr/bin/env bash
# Build RocksDB shared library using zig cc/c++ and install it into the
# caller's resources directory so Maven bundles it in the JAR.
#
# Supports cross-compilation: runs on any host but can produce a binary
# for any supported target by passing a TARGET_CLASSIFIER.
#
# Usage:
#   ./scripts/build-rocksdb.sh <output-resources-dir> <target-classifier>
#
# target-classifier: osx-aarch64 | linux-x86_64 | linux-aarch64
#
# Example (Maven exec plugin):
#   ./scripts/build-rocksdb.sh /path/to/native/osx-aarch64/src/main/resources osx-aarch64
set -euo pipefail

if [ $# -lt 2 ]; then
    echo "Usage: $0 <output-resources-dir> <target-classifier>" >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
PROJECT_DIR="$(cd "$SCRIPT_DIR/.." && pwd)"   # multi-module root
ROCKSDB_DIR="$PROJECT_DIR/rocksdb"
PLUGIN_SRC_DIR="$PROJECT_DIR/native/ffm"
# Resolve to absolute path before any cd changes the working directory
mkdir -p "$1"
OUTPUT_RESOURCES="$(cd "$1" && pwd)"
CLASSIFIER="$2"
JOBS="${ROCKSDB_BUILD_JOBS:-$(sysctl -n hw.logicalcpu 2>/dev/null || nproc 2>/dev/null || echo "${NUMBER_OF_PROCESSORS:-4}")}"

# ---------------------------------------------------------------------------
# Map classifier → (zig target triple, library name, RocksDB platform)
# ---------------------------------------------------------------------------
case "$CLASSIFIER" in
    osx-aarch64)
        ZIG_TARGET="aarch64-macos"
        LIB_NAME="librocksdb.dylib"
        TARGET_OS="Darwin"
        ;;
    linux-x86_64)
        ZIG_TARGET="x86_64-linux-gnu"
        LIB_NAME="librocksdb.so"
        TARGET_OS="Linux"
        ;;
    linux-aarch64)
        ZIG_TARGET="aarch64-linux-gnu"
        LIB_NAME="librocksdb.so"
        TARGET_OS="Linux"
        ;;
    *)
        echo "Unsupported classifier: $CLASSIFIER" >&2
        exit 1
        ;;
esac

DEST_DIR="$OUTPUT_RESOURCES/native/$CLASSIFIER"
mkdir -p "$DEST_DIR"

# Skip if already built from this exact submodule commit (CI cache or repeated
# local builds). Existence alone isn't enough: after a submodule bump a stale
# library kept loading and tests silently ran against the previous RocksDB.
# The stamp also covers this script and our plugin, so a build flag, dependency or
# plugin source change rebuilds.
ROCKSDB_SHA="$(git -C "$ROCKSDB_DIR" rev-parse HEAD 2>/dev/null || echo unknown)-$(git hash-object "$0" 2>/dev/null || echo unknown)-$(cat "$PLUGIN_SRC_DIR"/* | git hash-object --stdin 2>/dev/null || echo unknown)"
if [ -f "$DEST_DIR/$LIB_NAME" ] && [ -f "$DEST_DIR/ldb" ] \
    && [[ "$ROCKSDB_SHA" != *unknown* ]] \
    && [ "$(cat "$DEST_DIR/rocksdb.sha" 2>/dev/null)" = "$ROCKSDB_SHA" ]; then
    echo "[build-rocksdb] $DEST_DIR/$LIB_NAME already built from rocksdb $ROCKSDB_SHA, skipping build."
    exit 0
fi
if [[ "$ROCKSDB_SHA" == *unknown* ]]; then
    echo "[build-rocksdb] WARNING: git unavailable, cannot tell which rocksdb the existing library was built from; rebuilding." >&2
fi
# Drop the old stamp first: a build that fails after copying the new library
# must not leave the previous commit's stamp next to it.
rm -f "$DEST_DIR/rocksdb.sha"

# ---------------------------------------------------------------------------
# Detect whether we are cross-compiling
# ---------------------------------------------------------------------------
HOST_OS=$(uname -s)
HOST_ARCH=$(uname -m)
case "$HOST_OS" in
    Darwin) HOST_OS_NAME="osx" ;;
    Linux) HOST_OS_NAME="linux" ;;
    MINGW* | MSYS* | CYGWIN*) HOST_OS_NAME="windows" ;;
    *) HOST_OS_NAME="unknown" ;;
esac
case "$HOST_ARCH" in
    arm64 | aarch64) HOST_ARCH_NAME="aarch64" ;;
    x86_64) HOST_ARCH_NAME="x86_64" ;;
    *) HOST_ARCH_NAME="unknown" ;;
esac
HOST_CLASSIFIER="${HOST_OS_NAME}-${HOST_ARCH_NAME}"

# RocksDB's POSIX Makefile has no Windows target at all (see
# build-rocksdb-windows.sh), so this script cannot build ANY classifier —
# not even a macOS/Linux one — from a native Windows host: RocksDB's own
# build_detect_platform relies on POSIX uname/shell semantics, and
# windows-latest CI runners additionally have no GNU Make on PATH. Skip
# cleanly rather than fail the whole `mvn verify`; other CI matrix legs
# (macOS/Linux hosts) still build and validate this classifier normally.
if [ "$HOST_OS_NAME" = "windows" ]; then
    echo "[build-rocksdb] Skipping $CLASSIFIER on a Windows host: RocksDB's POSIX Makefile has no Windows build path. Use build-rocksdb-windows.sh for windows-* classifiers." >&2
    exit 0
fi

# Fail fast on missing host tools: otherwise the build gets minutes in before
# make reports a bare "zig: No such file or directory" (zstd/lz4) or
# "cmake: command not found" (snappy, below) from deep inside a sub-make.
for tool in zig cmake make; do
    if ! command -v "$tool" >/dev/null 2>&1; then
        echo "[build-rocksdb] Required tool '$tool' not found on PATH (see docs/how-to.md#prerequisites)." >&2
        exit 1
    fi
done
# Pinned to one Zig minor release: zig cc bundles its own clang/libc++, so a
# different Zig is a different compiler and a different libc++ ABI. Keep in
# sync with ZIG_VERSION in .github/workflows/{ci,publish,sonar}.yml.
REQUIRED_ZIG_MINOR="0.17"
ZIG_FOUND="$(zig version)"
case "$ZIG_FOUND" in
    "$REQUIRED_ZIG_MINOR" | "$REQUIRED_ZIG_MINOR".*) ;;
    *)
        echo "[build-rocksdb] Zig $REQUIRED_ZIG_MINOR.x required, found $ZIG_FOUND (see docs/how-to.md#prerequisites)." >&2
        exit 1
        ;;
esac

CROSS=""
if [ "$CLASSIFIER" != "$HOST_CLASSIFIER" ]; then
    CROSS=" (cross from $HOST_CLASSIFIER)"
fi

# ---------------------------------------------------------------------------
# Build
# ---------------------------------------------------------------------------
echo "[build-rocksdb] Building RocksDB $CLASSIFIER$CROSS with zig cc/c++ (jobs=$JOBS)..."

export CC="zig cc -target $ZIG_TARGET"
export CXX="zig c++ -target $ZIG_TARGET"
# ZSTD's/LZ4's own Makefiles archive their .o files (already correctly
# cross-compiled by $(CC) above) via the implicit $(AR) (`ar rcs ...`),
# which without this defaults to the host's native ar/binutils. That writes
# libzstd.a/liblz4.a in the host's own archive/symbol-table convention, not
# the target's -- when cross-compiling to macOS from Linux, the later
# `make shared_lib` link step (a genuinely Mach-O-aware linker) can't parse
# that archive and fails with "unknown cpu architecture". zig ar produces
# an archive the matching target linker understands, cross or not.
export AR="zig ar"
export PORTABLE=1
export TARGET_OS=$TARGET_OS
cd "$ROCKSDB_DIR"

# Our own C functions, compiled into $LIB_NAME through RocksDB's plugin hook (rocksdb/plugin/README.md).
# Copied, not symlinked: make writes object files next to the sources. Removed on exit so the
# submodule stays clean. ROCKSDB_PLUGINS is exported because every make call below must see it.
PLUGIN_DIR="$ROCKSDB_DIR/plugin/ffm"
SNAPPY_TOOLS_DIR=""
trap 'rm -rf "$PLUGIN_DIR" ${SNAPPY_TOOLS_DIR:+"$SNAPPY_TOOLS_DIR"}' EXIT
rm -rf "$PLUGIN_DIR"
cp -R "$PLUGIN_SRC_DIR" "$PLUGIN_DIR"
export ROCKSDB_PLUGINS=ffm

# zig cc/c++ treats some warnings as errors that RocksDB's own build does not
# expect (e.g. -Wunused-parameter in util/compression.cc). Suppress them for
# all builds so the Makefile does not abort on RocksDB's own code.
#
# -Wno-nullability-completeness: zig bundles its own libc++, whose headers
# are annotated with Objective-C-style nullability attributes; clang then
# warns on every RocksDB (and libc++-internal) declaration that doesn't
# repeat them. Irrelevant to a C++/RocksDB build and overwhelming: ~9600 of
# ~9610 total warnings in one release build were this single class, drowning
# out anything that might actually matter.
EXTRA_FLAGS="-Wno-error -Wno-nullability-completeness"

# Cross-compilation: existing .o files and make_config.mk are for the host
# architecture. Remove them so RocksDB's build_detect_platform regenerates
# the config and Make recompiles everything with the cross target.
rm -f make_config.mk
# No -j: `clean` would run clean-ext-libraries-all (rm -rf snappy*/zstd*/...)
# concurrently with clean-rocks' find over the whole tree, and BSD find aborts
# on a directory vanishing mid-walk (fts_read), leaving stale objects from the
# previous classifier behind -- the next cross link then fails on them.
make clean 2>/dev/null || true

# ---------------------------------------------------------------------------
# ZSTD/LZ4: build hermetically instead of relying on host-installed libs.
#
# RocksDB's own Makefile already knows how to fetch pinned,
# checksum-verified source tarballs for these and build each as a static
# archive (`libzstd.a`, `liblz4.a`) — the same recipe upstream's
# rocksdbjavastatic pipeline uses to ship codec libraries with no host
# dependency in the published JNI jars. Reuse those targets with our zig
# cross-compiler, then point the shared_lib build's -I/-L at the results so
# build_detect_platform's probe finds them and statically links them in.
#
# (zig cc's linker has no dynamic-library search fallback the way host cc
# does via LIBRARY_PATH, so the plain `-lzstd`/`-llz4` probes against a
# brew/apt-installed copy would silently fail to find it anyway — this step
# is a genuine capability, not a behavior change for a case that used to
# work.)
#
# ALLOW_BUILD_PARAMETER_CHANGE=1: `make libzstd.a liblz4.a` below runs with a
# bare CC/CXX, while the `make shared_lib` after it adds -I/-L for the
# archives just built — different strings trip RocksDB's
# build-parameter-signature guard even though these targets never touch
# RocksDB's object dir. The `make clean` above already guarantees a clean
# tree, so the guard has nothing to protect here.
export ALLOW_BUILD_PARAMETER_CHANGE=1
# DEBUG_LEVEL=0: this target name isn't among the ones rocksdb/Makefile
# auto-forces to 0 (clean/release/install/shared_lib/...), so it would
# otherwise fall through to the file's debug default (unoptimized, assertions
# on) and silently ship a slower zstd/lz4 inside an otherwise-release build.
make libzstd.a liblz4.a DEBUG_LEVEL=0 -j"$JOBS"
ZSTD_SRC_DIR="$(ls -d zstd-*/ | head -1)"
LZ4_SRC_DIR="$(ls -d lz4-*/ | head -1)"

# Snappy: same idea, but rocksdb/Makefile's libsnappy.a recipe drives
# Snappy's own CMake build, which reads CC/CXX (args included) from the
# environment but not AR -- it'd pick the host ar, same archive-format
# problem as above, so point CMAKE_AR/CMAKE_RANLIB at zig wrappers.
# CMAKE_SYSTEM_NAME/PROCESSOR put CMake in cross mode so it doesn't add
# host-only flags (e.g. a macOS -isysroot on a Linux target). Snappy's
# CMakeLists appends -Werror for clang unless CMAKE_CXX_FLAGS already
# matches "-Werror"; the leading -Werror defeats that so the trailing
# -Wno-error wins (zig's libc++ headers would otherwise fail the build).
# It also forces -fno-rtti, but RocksDB (USE_RTTI=1 below) subclasses
# snappy::Sink and needs its typeinfo: CMAKE_CXX_FLAGS_RELEASE is appended
# after CMAKE_CXX_FLAGS, so -frtti there wins.
SNAPPY_TOOLS_DIR="$(mktemp -d)"
printf '#!/usr/bin/env bash\nexec zig ar "$@"\n' > "$SNAPPY_TOOLS_DIR/ar"
printf '#!/usr/bin/env bash\nexec zig ranlib "$@"\n' > "$SNAPPY_TOOLS_DIR/ranlib"
chmod +x "$SNAPPY_TOOLS_DIR/ar" "$SNAPPY_TOOLS_DIR/ranlib"
make libsnappy.a DEBUG_LEVEL=0 -j"$JOBS" \
    EXTRA_CXXFLAGS="-Werror $EXTRA_FLAGS" \
    PLATFORM_CMAKE_FLAGS="-DCMAKE_BUILD_TYPE=Release -DCMAKE_CXX_FLAGS_RELEASE='-O3 -DNDEBUG -frtti' -DCMAKE_SYSTEM_NAME=$TARGET_OS -DCMAKE_SYSTEM_PROCESSOR=${ZIG_TARGET%%-*} -DCMAKE_AR=$SNAPPY_TOOLS_DIR/ar -DCMAKE_RANLIB=$SNAPPY_TOOLS_DIR/ranlib"
SNAPPY_SRC_DIR="$(ls -d snappy-*/ | head -1)"

# zlib: compiled directly instead of via rocksdb/Makefile's libz.a recipe,
# whose ./configure hardcodes Apple libtool as AR for macOS targets (breaks
# cross from Linux) and doesn't support MinGW at all. Only the in-memory
# deflate/inflate sources: RocksDB never uses zlib's gz* file API. The
# Makefile's zlib.net URL 404s once a release is superseded, and zlib.net
# serves CI runners an HTML page instead of the tarball, so fetch the
# identical release asset from GitHub (checksum still verified by the Makefile).
# GitHub release downloads 504 now and then, so fall back to zlib.net/fossils
# (an HTML page from it fails the checksum). A failed attempt leaves its file
# behind (no .DELETE_ON_ERROR), which make would then treat as up to date.
ZLIB_VER="$(awk '/^ZLIB_VER /{print $3}' Makefile)"
ZLIB_OK=
for prefix in "https://github.com/madler/zlib/releases/download/v$ZLIB_VER/zlib-" "https://zlib.net/fossils/zlib-"; do
    rm -f "zlib-$ZLIB_VER.tar.gz"
    if make "zlib-$ZLIB_VER.tar.gz" ZLIB_DOWNLOAD_PREFIX="$prefix"; then ZLIB_OK=1; break; fi
done
[ -n "$ZLIB_OK" ] || { echo "[build-rocksdb] zlib-$ZLIB_VER.tar.gz: every mirror failed" >&2; exit 1; }
rm -rf "zlib-$ZLIB_VER" && tar xzf "zlib-$ZLIB_VER.tar.gz"
(
    cd "zlib-$ZLIB_VER"
    for src in adler32 compress crc32 deflate infback inffast inflate inftrees trees uncompr zutil; do
        $CC -O3 -fPIC -c "$src.c" -o "$src.o"
    done
    rm -f ../libz.a && zig ar rcs ../libz.a ./*.o
)

# bzip2: compiled directly, same rationale as zlib above (its own Makefile
# hardcodes CC=gcc, so the env CC is ignored). Library sources only. Do NOT
# define BZ_NO_STDIO: that requires the embedder to supply bz_internal_error.
BZIP2_VER="$(awk '/^BZIP2_VER /{print $3}' Makefile)"
make "bzip2-$BZIP2_VER.tar.gz" BZIP2_DOWNLOAD_PREFIX="https://sourceware.org/pub/bzip2/bzip2-"
rm -rf "bzip2-$BZIP2_VER" && tar xzf "bzip2-$BZIP2_VER.tar.gz"
(
    cd "bzip2-$BZIP2_VER"
    for src in blocksort huffman crctable randtable compress decompress bzlib; do
        $CC -O2 -fPIC -D_FILE_OFFSET_BITS=64 -c "$src.c" -o "$src.o"
    done
    rm -f ../libbz2.a && zig ar rcs ../libbz2.a ./*.o
)

COMPRESSION_INCLUDES="-I$ROCKSDB_DIR/${ZSTD_SRC_DIR}lib -I$ROCKSDB_DIR/${LZ4_SRC_DIR}lib -I$ROCKSDB_DIR/${SNAPPY_SRC_DIR} -I$ROCKSDB_DIR/${SNAPPY_SRC_DIR}build -I$ROCKSDB_DIR/zlib-$ZLIB_VER -I$ROCKSDB_DIR/bzip2-$BZIP2_VER"

export CC="zig cc -target $ZIG_TARGET $COMPRESSION_INCLUDES -L$ROCKSDB_DIR"
export CXX="zig c++ -target $ZIG_TARGET $COMPRESSION_INCLUDES -L$ROCKSDB_DIR"

# USE_RTTI=1: with DEBUG_LEVEL=0 (release) and USE_RTTI unset, the Makefile
# adds -fno-rtti (see Makefile's DEBUG_LEVEL/USE_RTTI block). That's fine for
# $LIB_NAME itself, but tools/ldb.cc's Customizable-based option parsing needs
# RTTI (dynamic_cast) and fails to *link* without it — not a warning, a hard
# undefined-typeinfo-symbol error, because the affected classes (WriteBatch::
# Handler, Customizable, ...) end up with a vtable but no typeinfo emitted at
# all in that translation unit. Object files are reused as-is across the
# shared_lib and ldb/sst_dump make invocations below (ALLOW_BUILD_PARAMETER_
# CHANGE=1 disables the Makefile's own guard against exactly this kind of
# inconsistency), so USE_RTTI=1 must apply from this first invocation onward,
# not just the later ldb/sst_dump one — otherwise these objects get compiled
# once here without RTTI and are never recompiled.
#
# -Wl,-Bsymbolic (both this invocation and the ldb/sst_dump one below): zig
# c++ statically bundles its own libc++ into every C++ link output, so
# $LIB_NAME and ldb/sst_dump each embed an independent copy — without
# -Bsymbolic, ELF symbol interposition lets ldb/sst_dump's copy preempt
# $LIB_NAME's own libc++ calls at runtime, corrupting the heap. See
# [ADR 0008](../docs/adr/0008-ldb-sst-dump-dynamic-linking.md) for the full
# root-cause analysis and why this flag (not -Bsymbolic-functions, rejected by
# zig's -Wl, allowlist) is the fix.
make shared_lib USE_RTTI=1 EXTRA_LDFLAGS="-s -Wl,-Bsymbolic" EXTRA_CXXFLAGS="$EXTRA_FLAGS" EXTRA_CFLAGS="$EXTRA_FLAGS" -j"$JOBS"

# ---------------------------------------------------------------------------
# ldb / sst_dump: RocksDB's own admin/inspection CLIs (tools/ldb.cc,
# tools/sst_dump.cc), not part of the C API. LIB_MODE=shared links them
# against the $LIB_NAME we just built instead of relinking the whole (static)
# library into each binary: ~300KB/binary plus one shared
# librocksdb_tools.$EXT, versus ~15MB apiece with the default static link.
# DEBUG_LEVEL=0: unlike shared_lib, `ldb`/`sst_dump` are not among the target
# names the Makefile auto-forces to release mode, so without this they'd
# rebuild every tool source in (slower, assertions-on) debug mode instead.
make ldb sst_dump LIB_MODE=shared DEBUG_LEVEL=0 USE_RTTI=1 EXTRA_LDFLAGS="-s -Wl,-Bsymbolic" EXTRA_CXXFLAGS="$EXTRA_FLAGS" EXTRA_CFLAGS="$EXTRA_FLAGS" -j"$JOBS"

EXT="${LIB_NAME##*.}"
TOOLS_LIB="librocksdb_tools.$EXT"

# ldb/sst_dump reference $LIB_NAME's shared library by its versioned SONAME
# (e.g. librocksdb.11.8.dylib / librocksdb.so.11.8), not by the unversioned
# $LIB_NAME we extract for NativeLibrary's own FFM loading — the Makefile
# embeds $(SHARED3) = librocksdb[.so].$MAJOR.$MINOR as the -soname/-install_name
# of the shared lib (see `AM_SHARE`/$(SHARED3) target in Makefile). Recompute
# that name the same way the Makefile does, from include/rocksdb/version.h, and
# ship it as a small text file: NativeToolSupport reads it at extraction time
# and creates a symlink under that exact name next to the extracted $LIB_NAME,
# so the OS dynamic linker's bare-name lookup finds it without duplicating the
# ~17MB library content under two file names.
ROCKSDB_MAJOR=$(grep -E "ROCKSDB_MAJOR.[0-9]" include/rocksdb/version.h | cut -d ' ' -f 3)
ROCKSDB_MINOR=$(grep -E "ROCKSDB_MINOR.[0-9]" include/rocksdb/version.h | cut -d ' ' -f 3)
if [ "$EXT" = "dylib" ]; then
    SONAME="librocksdb.$ROCKSDB_MAJOR.$ROCKSDB_MINOR.dylib"
else
    SONAME="librocksdb.so.$ROCKSDB_MAJOR.$ROCKSDB_MINOR"
fi

# ---------------------------------------------------------------------------
# Install
# ---------------------------------------------------------------------------
cp "$ROCKSDB_DIR/$LIB_NAME" "$DEST_DIR/$LIB_NAME"
cp "$ROCKSDB_DIR/ldb" "$ROCKSDB_DIR/sst_dump" "$ROCKSDB_DIR/$TOOLS_LIB" "$DEST_DIR/"
chmod +x "$DEST_DIR/ldb" "$DEST_DIR/sst_dump"
echo "$SONAME" > "$DEST_DIR/librocksdb.soname"
echo "$ROCKSDB_SHA" > "$DEST_DIR/rocksdb.sha"
echo "[build-rocksdb] Installed: $DEST_DIR/$LIB_NAME, ldb, sst_dump, $TOOLS_LIB"
