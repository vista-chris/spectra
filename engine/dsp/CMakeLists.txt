cmake_minimum_required(VERSION 3.22)
project(spectra_dsp VERSION 0.12.0 LANGUAGES CXX)

option(SPECTRA_BUILD_TESTS "Build host-side tests for the platform-neutral DSP core" OFF)

add_library(spectra_core STATIC
    src/engine_core.cpp
    src/level_analyzer.cpp
    src/rta_analyzer.cpp
    src/spl_analyzer.cpp
    src/signal_generator.cpp
    src/transfer_analyzer.cpp
)
add_library(spectra::core ALIAS spectra_core)

target_include_directories(spectra_core PUBLIC
    $<BUILD_INTERFACE:${CMAKE_CURRENT_SOURCE_DIR}/include>
)
target_compile_features(spectra_core PUBLIC cxx_std_17)
set_target_properties(spectra_core PROPERTIES
    CXX_EXTENSIONS OFF
    POSITION_INDEPENDENT_CODE ON
)

if(MSVC)
    target_compile_options(spectra_core PRIVATE /W4 /permissive-)
else()
    target_compile_options(spectra_core PRIVATE -Wall -Wextra -Wpedantic)
endif()

if(SPECTRA_BUILD_TESTS)
    enable_testing()
    find_package(Threads REQUIRED)
    add_executable(spectra_core_tests tests/core_tests.cpp)
    target_link_libraries(spectra_core_tests PRIVATE spectra_core Threads::Threads)
    target_compile_features(spectra_core_tests PRIVATE cxx_std_17)
    set_target_properties(spectra_core_tests PROPERTIES CXX_EXTENSIONS OFF)
    if(MSVC)
        target_compile_options(spectra_core_tests PRIVATE /W4 /permissive-)
    else()
        target_compile_options(spectra_core_tests PRIVATE -Wall -Wextra -Wpedantic)
    endif()
    add_test(NAME spectra_core_tests COMMAND spectra_core_tests)

    add_executable(spectra_rta_tests tests/rta_tests.cpp)
    target_link_libraries(spectra_rta_tests PRIVATE spectra_core)
    target_compile_features(spectra_rta_tests PRIVATE cxx_std_17)
    set_target_properties(spectra_rta_tests PROPERTIES CXX_EXTENSIONS OFF)
    if(MSVC)
        target_compile_options(spectra_rta_tests PRIVATE /W4 /permissive-)
    else()
        target_compile_options(spectra_rta_tests PRIVATE -Wall -Wextra -Wpedantic)
    endif()
    add_test(NAME spectra_rta_tests COMMAND spectra_rta_tests)

    add_executable(spectra_spl_tests tests/spl_tests.cpp)
    target_link_libraries(spectra_spl_tests PRIVATE spectra_core)
    target_compile_features(spectra_spl_tests PRIVATE cxx_std_17)
    set_target_properties(spectra_spl_tests PROPERTIES CXX_EXTENSIONS OFF)
    if(MSVC)
        target_compile_options(spectra_spl_tests PRIVATE /W4 /permissive-)
    else()
        target_compile_options(spectra_spl_tests PRIVATE -Wall -Wextra -Wpedantic)
    endif()
    add_test(NAME spectra_spl_tests COMMAND spectra_spl_tests)

    add_executable(spectra_generator_tests tests/generator_tests.cpp)
    target_link_libraries(spectra_generator_tests PRIVATE spectra_core)
    target_compile_features(spectra_generator_tests PRIVATE cxx_std_17)
    set_target_properties(spectra_generator_tests PROPERTIES CXX_EXTENSIONS OFF)
    if(MSVC)
        target_compile_options(spectra_generator_tests PRIVATE /W4 /permissive-)
    else()
        target_compile_options(spectra_generator_tests PRIVATE -Wall -Wextra -Wpedantic)
    endif()
    add_test(NAME spectra_generator_tests COMMAND spectra_generator_tests)

    add_executable(spectra_transfer_tests tests/transfer_tests.cpp)
    target_link_libraries(spectra_transfer_tests PRIVATE spectra_core)
    target_compile_features(spectra_transfer_tests PRIVATE cxx_std_17)
    set_target_properties(spectra_transfer_tests PROPERTIES CXX_EXTENSIONS OFF)
    if(MSVC)
        target_compile_options(spectra_transfer_tests PRIVATE /W4 /permissive-)
    else()
        target_compile_options(spectra_transfer_tests PRIVATE -Wall -Wextra -Wpedantic)
    endif()
    add_test(NAME spectra_transfer_tests COMMAND spectra_transfer_tests)
endif()
