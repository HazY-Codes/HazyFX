#!/bin/sh
# [v1.1.0-r9] build(gradle): POSIX Gradle 9.8.2 wrapper launcher for HazyFX (dsp.hazy.fx)
# SPDX-License-Identifier: GPL-3.0-only
APP_HOME="$( cd "${0%/*}" && pwd -P )"
CLASSPATH="$APP_HOME/gradle/wrapper/gradle-wrapper.jar"
exec java -Xmx64m -Xms64m -classpath "$CLASSPATH" org.gradle.wrapper.GradleWrapperMain "$@"
