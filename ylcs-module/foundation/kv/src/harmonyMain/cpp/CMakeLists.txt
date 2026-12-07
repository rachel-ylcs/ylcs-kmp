cmake_minimum_required(VERSION 3.20)
project(rachel_kv_harmony LANGUAGES C CXX)

add_subdirectory("${RACHEL_CPP_SOURCE_DIRS}" "${CMAKE_CURRENT_BINARY_DIR}/kv")
