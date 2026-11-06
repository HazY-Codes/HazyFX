# SPDX-License-Identifier: GPL-3.0-only
# HazyFX (dsp.hazy.fx) Native C++23 RBJ Biquad, FFT Telemetry, BS2B Crossfeed & Convolver [v1.2.0-r14]

cmake_minimum_required(VERSION 4.4.5)

if(POLICY CMP0212)
    cmake_policy(SET CMP0212 NEW)
endif()
if(POLICY CMP0157)
    cmake_policy(SET CMP0157 NEW)
endif()
if(POLICY CMP0195)
    cmake_policy(SET CMP0195 NEW)
endif()
if(POLICY CMP0215)
    cmake_policy(SET CMP0215 NEW)
endif()

project(hazyfx_dsp VERSION 1.2.0 LANGUAGES C CXX)

set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

if(NOT DEFINED HAZYFX_VERSION_STRING)
    set(HAZYFX_VERSION_STRING "v1.2.0-r14")
endif()
if(NOT DEFINED HAZYFX_REVISION)
    set(HAZYFX_REVISION 14)
endif()

add_library(hazyfx_dsp SHARED
    hazyfx_dsp_jni.cpp
)

target_compile_features(hazyfx_dsp PUBLIC cxx_std_23)

target_compile_definitions(hazyfx_dsp PRIVATE
    HAZYFX_VERSION_STRING="${HAZYFX_VERSION_STRING}"
    HAZYFX_REVISION=${HAZYFX_REVISION}
)

target_compile_options(hazyfx_dsp PRIVATE
    -Wall
    -Wextra
    -O3
    -ffast-math
    -fno-exceptions
    -fno-rtti
)

target_link_options(hazyfx_dsp PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(hazyfx_dsp PRIVATE
    log
    android
)
