cmake_minimum_required(VERSION 3.16)
project(rachel_harmony_tls C)

set(ENABLE_PROGRAMS OFF CACHE BOOL "" FORCE)
set(ENABLE_TESTING OFF CACHE BOOL "" FORCE)
set(TF_PSA_CRYPTO_USER_CONFIG_FILE "${CMAKE_CURRENT_SOURCE_DIR}/crypto_config.h" CACHE FILEPATH "" FORCE)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(CMAKE_C_VISIBILITY_PRESET hidden)
add_subdirectory("${MBEDTLS_SOURCE_DIR}" mbedtls)

add_library(rachel_tls STATIC rachel_tls.c)
target_link_libraries(rachel_tls PRIVATE mbedtls mbedx509 tfpsacrypto)
