#!/bin/bash
# Builds the ffmpeg program Tadtor carries on Android, with the phone's video chip (MediaCodec through the NDK),
# x264 as the fallback encoder and LAME for MP3. Runs in Git Bash on Windows; needs no make or compiler of its own.
#
#   android-ffmpeg/build.sh <work folder without spaces> <abi...>      e.g.  build.sh /c/Users/me/ffbuild arm64-v8a x86_64
#
# The work folder holds dl/ (android-ndk-r27d-windows.zip, ffmpeg-7.1.1.tar.xz, lame-3.100.tar.gz, x264-stable.tar.bz2).
# The result goes to composeApp/src/androidMain/jniLibs/<abi>/libffmpeg.so, which the app runs as a program.
set -e
WORK=$1; shift
HERE=$(cd "$(dirname "$0")" && pwd)
API=26
JOBS=$(nproc)

cd "$WORK"
[ -d ndk ] || { mkdir ndk; unzip -q dl/ndk.zip -d ndk; }
NDK=$(ls -d "$WORK"/ndk/android-ndk-*)
TC=$NDK/toolchains/llvm/prebuilt/windows-x86_64
MAKE=$NDK/prebuilt/windows-x86_64/bin/make.exe
# configure scripts need a temp folder written the Bash way
export TMPDIR=$WORK/tmp
mkdir -p "$TMPDIR"
mkdir -p src
cd src
[ -d ffmpeg-7.1.1 ] || tar xf ../dl/ffmpeg-7.1.1.tar.xz
# libavfilter has more objects than a Windows command line holds: hand them to the archiver in a file
grep -q '\.objs' ffmpeg-7.1.1/ffbuild/library.mak || sed -i 's|^\t$(AR) $(ARFLAGS) $(AR_O) $^$|\t$(file >$@.objs,$^)\n\t$(AR) $(ARFLAGS) $(AR_O) @$@.objs|' ffmpeg-7.1.1/ffbuild/library.mak
[ -d lame-3.100 ] || tar xf ../dl/lame-3.100.tar.gz
[ -d x264-stable ] || tar xf ../dl/x264-stable.tar.bz2

for ABI in "$@"; do
    if [ "$ABI" = arm64-v8a ]; then ARCH=aarch64; CPU=armv8-a; else ARCH=x86_64; CPU=x86-64; fi
    TRIPLE=$ARCH-linux-android
    OUT=$WORK/out/$ABI
    BIN=$WORK/bin/$ABI
    mkdir -p "$OUT" "$BIN"
    # the NDK's clang as a cross compiler, without its .cmd wrappers
    printf '#!/bin/sh\nexec "%s/bin/clang.exe" --target=%s%s "$@"\n' "$TC" "$TRIPLE" "$API" > "$BIN/cc"
    chmod +x "$BIN/cc"
    # make under its plain name too, for the Makefiles that call make inside make
    printf '#!/bin/sh\nexec "%s" "$@"\n' "$MAKE" > "$BIN/make"
    chmod +x "$BIN/make"
    # the LLVM tools run through Bash, which turns /c/... paths into ones Windows programs read; strings is for x264's byte-order test
    for t in ar ranlib nm strip strings; do
        printf '#!/bin/sh\nexec "%s/bin/llvm-%s.exe" "$@"\n' "$TC" "$t" > "$BIN/$t"
        chmod +x "$BIN/$t"
    done
    # just enough pkg-config for ffmpeg to find x264
    cat > "$BIN/pkg-config" <<EOF
#!/bin/sh
for a in "\$@"; do case "\$a" in
  --version|--modversion) echo 0.29; exit 0 ;;
  --cflags) echo "-I$OUT/include"; exit 0 ;;
  --libs) echo "-L$OUT/lib -lx264 -lm"; exit 0 ;;
esac; done
case "\$*" in *x264*) [ -f "$OUT/lib/libx264.a" ] ;; *) exit 1 ;; esac
EOF
    chmod +x "$BIN/pkg-config"
    export PATH="$BIN:$TC/bin:$PATH" CC=$BIN/cc AR=$BIN/ar RANLIB=$BIN/ranlib STRIP=$BIN/strip NM=$BIN/nm

    if [ ! -f "$OUT/lib/libx264.a" ]; then
        rm -rf "b-x264-$ABI"; cp -r x264-stable "b-x264-$ABI"; cd "b-x264-$ABI"
        ./configure --prefix="$OUT" --host=$TRIPLE --enable-static --enable-pic --disable-cli --disable-opencl \
            $([ $ARCH = x86_64 ] && echo --disable-asm) --extra-cflags="-O3"
        "$MAKE" -j$JOBS; "$MAKE" install
        cd ..
    fi
    if [ ! -f "$OUT/lib/libmp3lame.a" ]; then
        rm -rf "b-lame-$ABI"; cp -r lame-3.100 "b-lame-$ABI"; cd "b-lame-$ABI"
        ./configure --prefix="$OUT" --host=$ARCH-linux --enable-static --disable-shared --disable-frontend --disable-decoder CFLAGS="-O3"
        "$MAKE" -j$JOBS
        # make install runs libtool through a shell path with a space in it, so the two files are copied by hand
        mkdir -p "$OUT/include/lame"
        cp libmp3lame/.libs/libmp3lame.a "$OUT/lib/"
        cp include/lame.h "$OUT/include/lame/"
        cd ..
    fi
    rm -rf "b-ffmpeg-$ABI"; mkdir "b-ffmpeg-$ABI"; cd "b-ffmpeg-$ABI"
    ../ffmpeg-7.1.1/configure --prefix="$OUT" --target-os=android --arch=$ARCH --cpu=$CPU --enable-cross-compile \
        --cc="$BIN/cc" --host-cc="$BIN/cc" --nm="$BIN/nm" --ar="$BIN/ar" --ranlib="$BIN/ranlib" --strip="$BIN/strip" \
        --pkg-config="$BIN/pkg-config" \
        --enable-gpl --enable-version3 --enable-static --disable-shared --enable-pic \
        --disable-doc --disable-ffplay --disable-ffprobe --disable-debug --disable-network --disable-autodetect \
        --enable-jni --enable-mediacodec --enable-zlib --enable-libx264 --enable-libmp3lame \
        $([ $ARCH = x86_64 ] && echo --disable-x86asm) \
        --extra-cflags="-O3 -I$OUT/include" --extra-ldflags="-L$OUT/lib" --extra-libs="-lmediandk -lm"
    # the NDK's make is a Windows program: it reads C:/... where configure wrote /c/...
    sed -i "s|$WORK|$(cd "$WORK" && pwd -W)|g" Makefile ffbuild/config.mak
    "$MAKE" -j$JOBS ffmpeg
    mkdir -p "$HERE/../composeApp/src/androidMain/jniLibs/$ABI"
    "$BIN/strip" -o "$HERE/../composeApp/src/androidMain/jniLibs/$ABI/libffmpeg.so" ffmpeg
    cd ..
done
