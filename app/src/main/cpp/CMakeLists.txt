# SPDX-License-Identifier: GPL-3.0-only
# HazyFX (dsp.hazy.fx) CMake 4.4.5 Native C++23 Build Configuration [v1.1.0-r12]
cmake_minimum_required(VERSION 4.4.5)

cmake_policy(SET CMP0212 NEW)
cmake_policy(SET CMP0157 NEW)
cmake_policy(SET CMP0195 NEW)
cmake_policy(SET CMP0215 NEW)

project(hazyfx_dsp VERSION 1.1.0 LANGUAGES C CXX)

set(CMAKE_CXX_EXTENSIONS OFF)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)

if(NOT DEFINED HAZYFX_VERSION_STRING)
    set(HAZYFX_VERSION_STRING "v1.1.0-r12")
endif()
if(NOT DEFINED HAZYFX_REVISION)
    set(HAZYFX_REVISION 12)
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

find_library(LOG_LIB log REQUIRED)
find_library(AAUDIO_LIB aaudio REQUIRED)
find_library(ANDROID_LIB android REQUIRED)

target_link_libraries(hazyfx_dsp PRIVATE
    ${LOG_LIB}
    ${AAUDIO_LIB}
    ${ANDROID_LIB}
)
