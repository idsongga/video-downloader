#!/usr/bin/env bash
set -euo pipefail
project="$(cd "$(dirname "$0")/.." && pwd)"
ndk="${ANDROID_NDK_HOME:-${ANDROID_HOME}/ndk/28.2.13676358}"
toolchain="$ndk/toolchains/llvm/prebuilt/linux-x86_64/bin"
cc="$toolchain/aarch64-linux-android30-clang"
work="$project/.native-build"
prefix="$work/prefix"
mkdir -p "$work" "$prefix" "$project/app/src/main/jniLibs/arm64-v8a" "$project/app/src/main/assets/licenses"
cd "$work"
curl --fail --location --retry 3 -o lame.tar.gz https://deb.debian.org/debian/pool/main/l/lame/lame_3.100.orig.tar.gz
echo "83e260acbe4389b54fe08e0bdbf7cddb  lame.tar.gz" | md5sum -c -
curl --fail --location --retry 3 -o ffmpeg.tar.xz https://ffmpeg.org/releases/ffmpeg-7.1.2.tar.xz
tar -xf lame.tar.gz
tar -xf ffmpeg.tar.xz
cd lame-3.100
CC="$cc" AR="$toolchain/llvm-ar" RANLIB="$toolchain/llvm-ranlib" \
  CFLAGS="-O2 -fPIC -Wno-error=implicit-function-declaration" \
  ./configure --host=aarch64-linux-android --prefix="$prefix" --disable-shared --enable-static --disable-frontend --disable-decoder
make -j"$(nproc)"
make install
cp COPYING "$project/app/src/main/assets/licenses/LAME-COPYING.txt"
cd "$work/ffmpeg-7.1.2"
./configure --prefix="$prefix" --target-os=android --arch=aarch64 --enable-cross-compile \
  --cc="$cc" --cxx="$toolchain/aarch64-linux-android30-clang++" --ar="$toolchain/llvm-ar" \
  --ranlib="$toolchain/llvm-ranlib" --strip="$toolchain/llvm-strip" \
  --enable-static --disable-shared --disable-doc --disable-debug --disable-ffplay --disable-ffprobe \
  --disable-autodetect --disable-network --disable-avdevice --disable-encoders --enable-encoder=libmp3lame \
  --disable-muxers --enable-muxer=mp3 --disable-protocols --enable-protocol=file,pipe \
  --enable-libmp3lame --enable-pic --extra-cflags="-I$prefix/include -fPIE" \
  --extra-ldflags="-L$prefix/lib -pie -Wl,-z,max-page-size=16384" --extra-libs="-lm"
make -j"$(nproc)" ffmpeg
cp ffmpeg "$project/app/src/main/jniLibs/arm64-v8a/libffmpeg.so"
"$toolchain/llvm-strip" --strip-unneeded "$project/app/src/main/jniLibs/arm64-v8a/libffmpeg.so"
cp COPYING.LGPLv2.1 "$project/app/src/main/assets/licenses/FFmpeg-LGPLv2.1.txt"
cp COPYING.LGPLv3 "$project/app/src/main/assets/licenses/FFmpeg-LGPLv3.txt"
"$toolchain/llvm-readelf" -h -l -d "$project/app/src/main/jniLibs/arm64-v8a/libffmpeg.so" > "$work/engine-elf.txt"
# Retain archives for corresponding-source availability alongside the APK.
sha256sum "$work/lame.tar.gz" "$work/ffmpeg.tar.xz" > "$work/source-SHA256.txt"
