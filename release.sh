#!/bin/bash

if [[ -z "$KEM_JDK" ]]; then
  if [[ "$MSYSTEM" == "MINGW64" ]]; then
    KEM_JDK=/c/Progs/Java/jdk1.8
  else
    KEM_JDK=/opt/jdk8u472-b08
  fi
fi

if [[ -z "$KEM_PROGUARD_JAR" ]]; then
  if [[ "$MSYSTEM" == "MINGW64" ]]; then
      KEM_JDK=/c/Progs/proguard6.2.2/lib/proguard.jar
    else
      KEM_PROGUARD_JAR=/opt/proguard6.2.2/lib/proguard.jar
    fi
fi

REVISION=$(git describe --tags --always HEAD)
printf "Manifest-Version: 1.0\r\nGit-Revision: $REVISION\r\n\r\n" > src/main/META-INF/version.mf

rm -rf ./build/kemnnmod
rm -rf ./build/kemnnx64
mkdir build
mkdir build/kemnnmod
mkdir build/kemnnmod/lang
mkdir build/kemnnmod/uei
mkdir build/kemnnx64
mkdir build/kemnnx64/lang
mkdir build/kemnnx64/uei
mkdir build/kemnnx64/.package

#TODO: add uei to git

# win32

cd home || exit 1

cp ./*.dll ../build/kemnnmod/
cp lang/* ../build/kemnnmod/lang/
cp sensorsimulator.jar ../build/kemnnmod/
cp m3g_lwjgl.jar ../build/kemnnmod/
cp m3g_swerve.jar ../build/kemnnmod/
cp micro3d_dll.jar ../build/kemnnmod/
cp micro3d_gl.jar ../build/kemnnmod/
cp micro3d_sw.jar ../build/kemnnmod/
cp KEmulator.bat ../build/kemnnmod/ #TODO: add windows exe to git
rm ../build/kemnnmod/M7*.dll

cd ../win/obf || exit 1
"$KEM_JDK"/bin/java -jar "$KEM_PROGUARD_JAR" @config.txt

cp KEmulator.jar ../../build/kemnnmod/KEmulator.jar
"$KEM_JDK"/bin/jar uf ../../build/kemnnmod/KEmulator.jar -C ../../src/main META-INF/version.mf

# multi

cd ../../home || exit 1

cp lang/* ../build/kemnnx64/lang/
cp sensorsimulator.jar ../build/kemnnx64/
cp lwjgl*.jar ../build/kemnnx64/
cp swt*.jar ../build/kemnnx64/
cp lib* ../build/kemnnx64/
cp jinput* ../build/kemnnx64/
cp micro3d_sw.jar ../build/kemnnx64/
cp micro3d_gl.jar ../build/kemnnx64/
cp builder.jar ../build/kemnnx64/
cp .package/* ../build/kemnnx64/.package/

dos2unix kemulator.sh
chmod +x kemulator.sh
dos2unix builder.sh
chmod +x builder.sh

cp kemulator.sh ../build/kemnnx64/
cp builder.sh ../build/kemnnx64/
cp KEmulator.bat ../build/kemnnx64/

cd ../x64/obf || exit 1
"$KEM_JDK"/bin/java -jar "$KEM_PROGUARD_JAR" @config.txt

cp KEmulator.jar ../../build/kemnnx64/KEmulator.jar
"$KEM_JDK"/bin/jar uf ../../build/kemnnx64/KEmulator.jar -C ../../src/main META-INF/version.mf

# zip

cd ../../build || exit 1

rm -rf jdk
unzip -d jdk jdk.zip || (curl -o jdk.zip https://cdn.azul.com/zulu/bin/zulu8.98.0.201-ca-jdk8.0.514-win_i686.zip && unzip -d jdk jdk.zip) || rm -rf jdk; exit 1
cp -r "jdk/zulu8.98.0.201-ca-jdk8.0.514-win_i686/jre" kemnnmod/ || rm -rf jdk; exit 1
rm -rf jdk

zip -r -u kemnnmod.zip kemnnmod/*
zip -r -u kemnnx64.zip kemnnx64/*
7z a kemnnx64.zip kemnnx64/kemulator.sh -stm1
7z a kemnnx64.zip kemnnx64/builder.sh -stm1


