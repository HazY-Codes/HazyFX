# [v1.0.0-r3] build(cpp): configure CMake 4.4.0 build for libhazyfx_dsp.so with dynamic SemVer macros
# SPDX-License-Identifier: GPL-3.0-only

cmake_minimum_required(VERSION 4.4.0)
project("hazyfx_dsp" VERSION 1.0.0 LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 23)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

if(NOT DEFINED HAZYFX_VERSION_STRING)
    set(HAZYFX_VERSION_STRING "v1.0.0-r3")
endif()

if(NOT DEFINED HAZYFX_REVISION)
    set(HAZYFX_REVISION 3)
endif()

add_library(
    hazyfx_dsp
    SHARED
    hazyfx_dsp_jni.cpp
)

target_compile_definitions(
    hazyfx_dsp
    PRIVATE
    HAZYFX_VERSION_STRING="${HAZYFX_VERSION_STRING}"
    HAZYFX_REVISION=${HAZYFX_REVISION}
)

find_library(
    log-lib
    log
)

target_compile_options(
    hazyfx_dsp
    PRIVATE
    -O3
    -ffast-math
    -Wall
    -Wextra
)

target_link_libraries(
    hazyfx_dsp
    ${log-lib}
)
