cmake_minimum_required(VERSION 3.22)
project(darts_intent LANGUAGES C CXX)

include(FetchContent)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(LLAMA_BUILD_COMMON OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_CPU_REPACK OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL OFF CACHE BOOL "" FORCE)
if(ANDROID_ABI STREQUAL "x86_64")
    set(GGML_AVX OFF CACHE BOOL "" FORCE)
    set(GGML_AVX2 OFF CACHE BOOL "" FORCE)
    set(GGML_FMA OFF CACHE BOOL "" FORCE)
    set(GGML_F16C OFF CACHE BOOL "" FORCE)
    set(GGML_BMI2 OFF CACHE BOOL "" FORCE)
endif()
FetchContent_Declare(llama_cpp
    URL https://codeload.github.com/ggml-org/llama.cpp/tar.gz/refs/tags/v1.3.0
    URL_HASH SHA256=dd8df5a3c2ce85d42f6a5fbaedfaac9211916fa39c1ed5b2ddf34bbc6b1f097c
)
FetchContent_MakeAvailable(llama_cpp)

add_library(darts_intent SHARED darts_intent.cpp)
target_compile_features(darts_intent PRIVATE cxx_std_17)
target_link_libraries(darts_intent PRIVATE llama log)
# Whisper and llama.cpp each bring their own private copy of ggml.
target_link_options(darts_intent PRIVATE "-Wl,--exclude-libs,ALL"
    "-Wl,--version-script,${CMAKE_CURRENT_SOURCE_DIR}/jni.exports")
set_property(TARGET darts_intent APPEND PROPERTY LINK_DEPENDS
    "${CMAKE_CURRENT_SOURCE_DIR}/jni.exports")
