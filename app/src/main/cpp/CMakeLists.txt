cmake_minimum_required(VERSION 3.22.1)

project("webtoapp_native" C CXX)

set(CMAKE_CXX_STANDARD 17)
set(CMAKE_CXX_STANDARD_REQUIRED ON)

add_library(
    node_bridge
    SHARED
    node_bridge.cpp
)

find_library(
    log-lib
    log
)

find_library(
    dl-lib
    dl
)

target_link_libraries(
    node_bridge
    ${log-lib}
)

target_compile_options(node_bridge PRIVATE
    -ffunction-sections
    -fdata-sections
    -O2
    -DNDEBUG
)

set_target_properties(node_bridge PROPERTIES
    LINK_FLAGS "-Wl,--gc-sections -Wl,-z,max-page-size=16384"
)

add_executable(
    node_launcher
    node_launcher.c
)

add_executable(
    go_exec_loader
    go_exec_loader.c
)

set_property(TARGET node_launcher PROPERTY C_STANDARD 11)

target_compile_options(node_launcher PRIVATE
    -ffunction-sections
    -fdata-sections
    -O2
    -DNDEBUG
)

target_link_libraries(
    node_launcher
    ${log-lib}
    ${dl-lib}
)

set_target_properties(node_launcher PROPERTIES
    LINK_FLAGS "-Wl,--gc-sections -Wl,-z,max-page-size=16384"
)

set_property(TARGET go_exec_loader PROPERTY C_STANDARD 11)

target_compile_options(go_exec_loader PRIVATE
    -ffunction-sections
    -fdata-sections
    -O2
    -DNDEBUG
)

set_target_properties(go_exec_loader PROPERTIES
    LINK_FLAGS "-Wl,--gc-sections -Wl,-z,max-page-size=16384"
)

add_library(
    perf_engine
    SHARED
    perf_engine.c
)

set_property(TARGET perf_engine PROPERTY C_STANDARD 11)

target_compile_options(perf_engine PRIVATE
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -O3
    -DNDEBUG
    -Wall
    -Wextra
)

target_link_libraries(
    perf_engine
    ${log-lib}
)

set_target_properties(perf_engine PROPERTIES
    LINK_FLAGS "-Wl,--gc-sections -Wl,--strip-all -Wl,-z,max-page-size=16384"
)

add_library(
    sys_optimizer
    SHARED
    sys_optimizer.c
    local_proxy_peer.c
)

if (WTA_HOST AND ANDROID_ABI STREQUAL "arm64-v8a")
    target_sources(sys_optimizer PRIVATE static_exec_loader.c)
    set_source_files_properties(static_exec_loader.c PROPERTIES COMPILE_OPTIONS "-O2")
endif()

set_property(TARGET sys_optimizer PROPERTY C_STANDARD 11)

target_compile_options(sys_optimizer PRIVATE
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -O3
    -DNDEBUG
    -Wall
    -Wextra
)

target_link_libraries(
    sys_optimizer
    ${log-lib}
)

set_target_properties(sys_optimizer PROPERTIES
    LINK_FLAGS "-Wl,--gc-sections -Wl,--strip-all -Wl,-z,max-page-size=16384"
)

add_library(
    browser_kernel
    SHARED
    browser_kernel.c
)

set_property(TARGET browser_kernel PROPERTY C_STANDARD 11)

target_compile_options(browser_kernel PRIVATE
    -fvisibility=hidden
    -ffunction-sections
    -fdata-sections
    -Os
    -DNDEBUG
    -Wall
    -Wextra
)

target_link_libraries(
    browser_kernel
    ${log-lib}
)

set_target_properties(browser_kernel PROPERTIES
    LINK_FLAGS "-Wl,--gc-sections -Wl,--strip-all -Wl,-z,max-page-size=16384"
)
