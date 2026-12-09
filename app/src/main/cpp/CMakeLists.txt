cmake_minimum_required(VERSION 3.22.1)

project(owlexllm LANGUAGES C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

# llama.cpp, pinned to one release so builds do not change under us. Settings follow the
# official Android example (examples/llama.android): shared libraries, CPU backends
# loaded at run time with one variant per CPU feature level, so the fastest kernels the
# phone supports are picked when the app starts.
set(BUILD_SHARED_LIBS     ON  CACHE BOOL "" FORCE)
set(LLAMA_BUILD_COMMON    ON  CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TESTS     OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_TOOLS     OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_EXAMPLES  OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_SERVER    OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_APP       OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_UI        OFF CACHE BOOL "" FORCE)
set(LLAMA_BUILD_HTML      OFF CACHE BOOL "" FORCE)
set(LLAMA_OPENSSL         OFF CACHE BOOL "" FORCE)
set(LLAMA_SUBPROCESS      OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE           OFF CACHE BOOL "" FORCE)
set(GGML_BACKEND_DL       ON  CACHE BOOL "" FORCE)
set(GGML_CPU_ALL_VARIANTS ON  CACHE BOOL "" FORCE)
set(GGML_LLAMAFILE        OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP           ON  CACHE BOOL "" FORCE)

include(FetchContent)
FetchContent_Declare(
        llama
        GIT_REPOSITORY https://github.com/ggml-org/llama.cpp
        GIT_TAG        b13085
        GIT_SHALLOW    TRUE
)
FetchContent_MakeAvailable(llama)

add_library(owlexllm SHARED owlex_llm.cpp)

# The deprecated single-batch helpers are not used, but llama.h still declares them.
target_compile_options(owlexllm PRIVATE -Wno-deprecated-declarations)

target_link_libraries(owlexllm
        llama
        llama-common
        android
        log)

# The terminal's pseudo-terminal (PTY) helper from Termux (see java/com/termux/NOTICE.md).
add_library(termux SHARED termux.c)
target_link_libraries(termux log)
