cmake_minimum_required(VERSION 3.20)
project(rachel_live_photo LANGUAGES CXX)

add_library(rachel_live_photo STATIC harmony.cpp)
target_include_directories(rachel_live_photo PRIVATE ${RACHEL_CPP_SOURCE_DIRS})
target_compile_features(rachel_live_photo PRIVATE cxx_std_17)
set_target_properties(rachel_live_photo PROPERTIES POSITION_INDEPENDENT_CODE ON)
