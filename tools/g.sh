#!/bin/bash
# 手机（arm64）上的构建入口：用文件锁串行化 Gradle，避免内存不足。
# 用法：tools/g.sh :app:assembleDebug
cd "$(dirname "$0")/.." || exit 1
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-arm64
export ANDROID_HOME=/opt/android-sdk
export ANDROID_SDK_ROOT=/opt/android-sdk
export PATH="$JAVA_HOME/bin:/opt/gradle-9.9.4/bin:$ANDROID_HOME/cmdline-tools/latest/bin:$PATH"
export GRADLE_USER_HOME=/root/.gradle
exec flock /tmp/giteelite-gradle.lock gradle "$@"
