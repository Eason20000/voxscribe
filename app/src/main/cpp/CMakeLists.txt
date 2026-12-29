# Native build entry for Voxscribe.
#
# Builds the vendored whisper.cpp as shared libraries (libwhisper.so + the
# ggml libs) plus libwhisper_jni.so, the thin JNI bridge behind WhisperBridge.kt.

cmake_minimum_required(VERSION 3.22.1)
project(voxscribe)

# Vendored whisper.cpp lives at the repo root under external/whisper.cpp.
# From app/src/main/cpp that is four directories up.
set(WHISPER_ROOT ${CMAKE_CURRENT_SOURCE_DIR}/../../../../external/whisper.cpp)

# Build whisper.cpp as shared libraries (libwhisper.so + ggml libs) so they
# land in the APK; trim everything we do not ship.
set(BUILD_SHARED_LIBS ON CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)

add_subdirectory(${WHISPER_ROOT} ${CMAKE_CURRENT_BINARY_DIR}/whisper.cpp)

# The JNI bridge — linking whisper provides the whisper.h/ggml.h include
# directories transitively (whisper exports them PUBLIC and links ggml PUBLIC).
add_library(whisper_jni SHARED whisper_jni.cpp)
find_library(log-lib log)
target_link_libraries(whisper_jni whisper ${log-lib})

# --- NPU engine: ONNX Runtime QNN EP on the Qualcomm Hexagon HTP ---
# arm64-v8a only — the turbo (fp16) variant needs __fp16; x86_64 APKs simply
# don't ship libnpu_jni.so, and the app falls back to the CPU engine there.
if (ANDROID_ABI STREQUAL "arm64-v8a")
    add_library(npu_jni SHARED npu/htp_whisper.cpp npu/whisper_mel.cpp)
    target_include_directories(npu_jni PRIVATE ${CMAKE_CURRENT_SOURCE_DIR}/npu/ort/include)
    target_compile_options(npu_jni PRIVATE -O3 -march=armv8.2-a+fp16)
    find_library(android-lib android)
    target_link_libraries(npu_jni ${log-lib} ${android-lib})
endif()
