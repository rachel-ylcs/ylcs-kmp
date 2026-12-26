cmake_minimum_required(VERSION 3.22)
project(rachel_mysql_harmony LANGUAGES C)

add_subdirectory("${RACHEL_CPP_SOURCE_DIRS}" "${CMAKE_CURRENT_BINARY_DIR}/mysql")
