#!/bin/bash

REVISION=$(git describe --tags --always HEAD)
printf "Manifest-Version: 1.0\r\nGit-Revision: $REVISION\r\n\r\n" > src/main/META-INF/version.mf
unix2dos src/main/META-INF/version.mf

rm -rf ./build/
mkdir build

CLASSPATH=lib/asm-all-5.2.jar:lib/jinput.jar:lib/jna-5.7.0.jar:lib/jna-platform-5.7.0.jar:lib/jutils.jar:lib/lwjgl.jar:lib/lwjgl3-swt-common.jar:lib/lwjgl-glfw.jar:lib/lwjgl-opengl.jar:lib/vlcj-4.7.3.jar:lib/vlcj-native-4.7.0.jar:lib/zip.jar:home/swt-win32-x86.jar

mkdir build/base
mkdir build/win
mkdir build/x64
mkdir build/m3g_lwjgl
mkdir build/m3g_swerve
mkdir build/micro3d_dll
mkdir build/micro3d_gl
mkdir build/micro3d_sw
mkdir build/uei
mkdir build/builder

find src/main -name "*.java" > build/sources.txt
find src/midp -name "*.java" >> build/sources.txt
find src/3d -name "*.java" >> build/sources.txt
find src/media -name "*.java" >> build/sources.txt
find src/nokia -name "*.java" >> build/sources.txt
find src/oem -name "*.java" >> build/sources.txt
find src/nnapi -name "*.java" >> build/sources.txt
find m3g_lwjgl/src -name "*.java" >> build/sources.txt
find micro3d_gl/src -name "*.java" >> build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH" -sourcepath "src/main:src/midp:src/3d:src/media:src/nokia:src/oem:src/nnapi:m3g_lwjgl/src:m3g_gl/src" -d "build/base" @build/sources.txt || exit 1

rm -r build/base/com/mascotcapsule/
rm -r build/base/javax/microedition/m3g/

find win/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "win/src" -d "build/win" @build/sources.txt || exit 1

find x64/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "x64/src" -d "build/x64" @build/sources.txt || exit 1

find m3g_lwjgl/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "m3g_lwjgl/src" -d "build/m3g_lwjgl" @build/sources.txt || exit 1
"$KEM_JDK"jar cf build/m3g_lwjgl.jar -C build/m3g_lwjgl . || exit 1

find m3g_swerve/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "m3g_swerve/src" -d "build/m3g_swerve" @build/sources.txt || exit 1
"$KEM_JDK"jar cf build/m3g_swerve.jar -C build/m3g_swerve . || exit 1

find micro3d_dll/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "micro3d_dll/src" -d "build/micro3d_dll" @build/sources.txt || exit 1
"$KEM_JDK"jar cf build/micro3d_dll.jar -C build/micro3d_dll . || exit 1

find micro3d_gl/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "micro3d_gl/src" -d "build/micro3d_gl" @build/sources.txt || exit 1
"$KEM_JDK"jar cf build/micro3d_gl.jar -C build/micro3d_gl . || exit 1

find micro3d_sw/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "micro3d_sw/src" -d "build/micro3d_sw" @build/sources.txt || exit 1
"$KEM_JDK"jar cf build/micro3d_sw.jar -C build/micro3d_sw . || exit 1

find builder/src -name "*.java" > build/sources.txt
"$KEM_JDK"javac -source 1.8 -target 1.8 -classpath "$CLASSPATH:build/base" -sourcepath "builder/src" -d "build/builder" @build/sources.txt || exit 1
"$KEM_JDK"jar cfm build/builder.jar builder/src/META-INF/MANIFEST.MF -C build/builder . || exit 1

mkdir build/KEmulator_jar
cp -r build/base/* build/KEmulator_jar/
cp -r build/win/* build/KEmulator_jar/
cp -r src/res/* build/KEmulator_jar/
cp src/media/emulator/javazoom/jl/decoder/*.ser build/KEmulator_jar/emulator/javazoom/jl/decoder/
cd build/KEmulator_jar || exit 1
jar xf ../../lib/asm-all-5.2.jar
jar xf ../../lib/jinput.jar
jar xf ../../lib/jna-5.7.0-win32.jar
jar xf ../../lib/jna-platform-5.7.0.jar
jar xf ../../lib/jutils.jar
jar xf ../../lib/lwjgl.jar
jar xf ../../lib/lwjgl3-swt-common.jar
jar xf ../../lib/lwjgl-glfw.jar
jar xf ../../lib/lwjgl-opengl.jar
jar xf ../../lib/vlcj-4.7.3.jar
jar xf ../../lib/vlcj-natives-4.7.0.jar
jar xf ../../lib/zip.jar
jar xf ../../home/swt-win32-x86.jar && rm version.txt
jar xf ../../home/lwjgl3-swt-windows-x86.jar
jar xf ../../home/lwjgl-natives-windows-x86.jar
jar xf ../../home/lwjgl-opengl-natives-windows-x86.jar
jar xf ../../home/lwjgl-glfw-natives-windows-x86.jar
cd ../..
mkdir build/KEmulator_jar/META-INF
cp -r src/main/META-INF/* build/KEmulator_jar/META-INF/

"$KEM_JDK"jar cfm build/KEmulator.jar src/main/META-INF/MANIFEST.MF -C build/KEmulator_jar . || exit 1
rm -r build/KEmulator_jar

mkdir build/KEmulator_x64_jar
cp -r build/base/* build/KEmulator_x64_jar/
cp -r build/x64/* build/KEmulator_x64_jar/
cp -r build/m3g_lwjgl/* build/KEmulator_x64_jar/
cp -r src/res/* build/KEmulator_x64_jar/
cp src/media/emulator/javazoom/jl/decoder/*.ser build/KEmulator_x64_jar/emulator/javazoom/jl/decoder/
cd build/KEmulator_x64_jar || exit 1
jar xf ../../lib/asm-all-5.2.jar
jar xf ../../lib/jinput.jar
jar xf ../../lib/jna-5.7.0.jar
jar xf ../../lib/jna-platform-5.7.0.jar
jar xf ../../lib/jutils.jar
jar xf ../../lib/lwjgl.jar
jar xf ../../lib/lwjgl3-swt-common.jar
jar xf ../../lib/lwjgl-glfw.jar
jar xf ../../lib/lwjgl-opengl.jar
jar xf ../../lib/vlcj-4.7.3.jar
jar xf ../../lib/vlcj-natives-4.7.0.jar
jar xf ../../lib/zip.jar
cd ../..
mkdir build/KEmulator_x64_jar/META-INF
cp -r src/main/META-INF/* build/KEmulator_x64_jar/META-INF/

"$KEM_JDK"jar cfm build/KEmulator_x64.jar src/main/META-INF/MANIFEST.MF -C build/KEmulator_x64_jar . || exit 1
rm -r build/KEmulator_x64_jar

"$KEM_JDK"javac -source 1.8 -target 1.8 -sourcepath "uei_src" -d "build/uei" uei_src/EmulatorExe.java
"$KEM_JDK"jar cf build/emulator.jar -C build/uei .

rm build/sources.txt

cp build/KEmulator.jar home/KEmulator.jar
cp build/KEmulator_x64.jar home/KEmulator_x64.jar
cp build/micro3d_*.jar home/
cp build/m3g_*.jar home/
cp build/builder.jar home/
cp build/emulator.jar home/uei/