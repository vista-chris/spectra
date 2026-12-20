cmake_minimum_required(VERSION 3.22)
project(spectra_android_engine LANGUAGES CXX)

set(SPECTRA_BUILD_TESTS OFF CACHE BOOL "Host tests are not built for Android" FORCE)
add_subdirectory(
    "${CMAKE_CURRENT_SOURCE_DIR}/../dsp"
    "${CMAKE_CURRENT_BINARY_DIR}/spectra_dsp"
)

find_package(oboe REQUIRED CONFIG)

add_library(spectra_engine SHARED
    android_input_engine.cpp
    android_output_engine.cpp
    jni_bridge.cpp
)

target_include_directories(spectra_engine PRIVATE
    "${CMAKE_CURRENT_SOURCE_DIR}"
)
target_compile_features(spectra_engine PRIVATE cxx_std_17)
target_compile_options(spectra_engine PRIVATE
    -Wall
    -Wextra
    -Wpedantic
    -Wno-deprecated-declarations
)
target_link_libraries(spectra_engine PRIVATE
    spectra_core
    oboe::oboe
)

# Android 15+ devices can use 16 KiB memory pages. Keep native libraries compatible.
target_link_options(spectra_engine PRIVATE
    "-Wl,-z,max-page-size=16384"
    "-Wl,-z,common-page-size=16384"
)
