cmake_minimum_required(VERSION 3.22.1)

project("smartads_native")

add_library(
    smartads_native
    SHARED
    native-lib.cpp
)

find_library(
    log-lib
    log
)

target_link_options(
    smartads_native
    PRIVATE
    "-Wl,-z,max-page-size=16384"
)

target_link_libraries(
    smartads_native
    ${log-lib}
)
