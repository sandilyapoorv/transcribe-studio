cmake_minimum_required(VERSION 3.22.1)
project(transcribe_whisper LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)
set(CMAKE_C_STANDARD 11)

set(WHISPER_DIR "${CMAKE_CURRENT_SOURCE_DIR}/whisper.cpp")

set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE OFF CACHE BOOL "" FORCE)
set(GGML_VULKAN OFF CACHE BOOL "" FORCE)
set(GGML_METAL OFF CACHE BOOL "" FORCE)
set(GGML_CUDA OFF CACHE BOOL "" FORCE)
set(GGML_BLAS OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)

add_subdirectory("${WHISPER_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/whisper_build" EXCLUDE_FROM_ALL)

find_library(LOG_LIB log)
find_library(ANDROID_LIB android)

add_library(whisper_jni SHARED
    "${CMAKE_CURRENT_SOURCE_DIR}/whisper_jni.cpp"
)

target_include_directories(whisper_jni PRIVATE
    "${WHISPER_DIR}/include"
    "${WHISPER_DIR}/ggml/include"
)

target_compile_options(whisper_jni PRIVATE
    -O3
    -fvisibility=hidden
    -fvisibility-inlines-hidden
)

# Android 15+ 16KB ELF page-size alignment support
target_link_options(whisper_jni PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(whisper_jni PRIVATE
    whisper
    ${LOG_LIB}
    ${ANDROID_LIB}
)
