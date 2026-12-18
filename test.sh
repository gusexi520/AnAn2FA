#!/usr/bin/env bash
set -eu
cd "$(dirname "$0")"
mkdir -p build/check
java com.sun.tools.javac.Main -encoding UTF-8 -cp libs/core-3.5.3.jar -d build/check src/offline/anan/totp/{Token,Safe,Qr,Migration,AppLock}.java test/Check.java test/MigrationCheck.java test/Scale.java test/AppLockCheck.java
java -cp build/check:libs/core-3.5.3.jar offline.anan.totp.Check
java -cp build/check:libs/core-3.5.3.jar offline.anan.totp.MigrationCheck "$@"
java -Xmx512m -Djava.awt.headless=true -cp build/check:libs/core-3.5.3.jar offline.anan.totp.Scale
# Simulated Android clipboard for host tests only. Never include test classes in the APK.
mkdir -p build/clipboard
java com.sun.tools.javac.Main -encoding UTF-8 -cp build/check -d build/clipboard src/offline/anan/totp/SecretClipboard.java $(find test/clipboard -name '*.java')
java -cp build/check:build/clipboard offline.anan.totp.ClipboardCheck
java -cp build/check:libs/core-3.5.3.jar offline.anan.totp.AppLockCheck
