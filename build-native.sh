#!/usr/bin/env bash
set -euxo pipefail
ROOT="$PWD"
export ANDROID_NDK_ROOT="$ANDROID_HOME/ndk/27.2.12479018"
TOOL="$ANDROID_NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
export PATH="$TOOL:$PATH"
WORK=$(mktemp -d)
cd "$WORK"
git clone --depth 1 --branch openssl-3.5.4 https://github.com/openssl/openssl.git
git clone --depth 1 https://code.videolan.org/videolan/x264.git
git clone --depth 1 --branch n7.1.1 https://github.com/FFmpeg/FFmpeg.git
for ABI in arm64-v8a armeabi-v7a; do
 if [[ "$ABI" == arm64-v8a ]]; then ARCH=aarch64; TARGET=aarch64-linux-android; SSL=android-arm64; else ARCH=arm; TARGET=armv7a-linux-androideabi; SSL=android-arm; fi
 PREFIX="$WORK/install-$ABI"; mkdir -p "$PREFIX"
 cp -a openssl "ssl-$ABI"; cd "ssl-$ABI"
 ./Configure "$SSL" -D__ANDROID_API__=26 no-shared no-tests --prefix="$PREFIX" --libdir=lib
 make -j2; make install_sw; cd ..
 cp -a x264 "x264-$ABI"; cd "x264-$ABI"
 CC="$TOOL/${TARGET}26-clang" AR=llvm-ar RANLIB=llvm-ranlib ./configure --host="$TARGET" --prefix="$PREFIX" --enable-static --enable-pic --disable-cli --disable-asm
 make -j2; make install; cd ..
 cp -a FFmpeg "ff-$ABI"; cd "ff-$ABI"
 PKG_CONFIG_PATH="$PREFIX/lib/pkgconfig" ./configure --target-os=android --arch="$ARCH" --enable-cross-compile --cc="$TOOL/${TARGET}26-clang" --cxx="$TOOL/${TARGET}26-clang++" --ar=llvm-ar --ranlib=llvm-ranlib --strip=llvm-strip --enable-gpl --enable-version3 --enable-libx264 --enable-openssl --disable-shared --enable-static --disable-doc --disable-ffplay --disable-ffprobe --disable-asm --disable-autodetect --pkg-config-flags=--static --extra-cflags="-I$PREFIX/include -fPIE" --extra-ldflags="-L$PREFIX/lib -pie"
 make -j2 ffmpeg
 mkdir -p "$ROOT/app/src/main/jniLibs/$ABI"; cp ffmpeg "$ROOT/app/src/main/jniLibs/$ABI/libffmpeg.so"; cd ..
done
