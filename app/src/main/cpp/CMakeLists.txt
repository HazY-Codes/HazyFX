# [v1.0.0-r1] build(cpp): configure CMake 3.31.1 build for libhazyfx_dsp.so (NDK r29)
# SPDX-License-Identifier: GPL-3.0-only

cmake_minimum_required(VERSION 3.31.1)
project("hazyfx_dsp" LANGUAGES CXX)

set(CMAKE_CXX_STANDARD 20)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_CXX_EXTENSIONS OFF)

add_library(
    hazyfx_dsp
    SHARED
    hazyfx_dsp_jni.cpp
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
