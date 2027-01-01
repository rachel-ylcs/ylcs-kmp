cmake_minimum_required(VERSION 3.20)
project(live_photo_jni LANGUAGES C CXX)

set(CMAKE_RUNTIME_OUTPUT_DIRECTORY "${NATIVE_OUTPUT_DIR}")
set(CMAKE_LIBRARY_OUTPUT_DIRECTORY "${NATIVE_OUTPUT_DIR}")

find_path(LIVE_PHOTO_SHARED_CPP_DIR include/live_photo.h PATHS ${RACHEL_CPP_SOURCE_DIRS}
    NO_DEFAULT_PATH NO_CMAKE_FIND_ROOT_PATH REQUIRED)
add_subdirectory("${LIVE_PHOTO_SHARED_CPP_DIR}" "${CMAKE_CURRENT_BINARY_DIR}/live-photo")
add_library(live_photo_jni SHARED live_photo_jni.cpp)
target_include_directories(live_photo_jni PRIVATE ${RACHEL_JNI_INCLUDE_DIRS})
target_compile_features(live_photo_jni PRIVATE cxx_std_17)
target_link_libraries(live_photo_jni PRIVATE rachel_live_photo)

if(NATIVE_OUTPUT_NAME)
    set_target_properties(live_photo_jni PROPERTIES OUTPUT_NAME "${NATIVE_OUTPUT_NAME}")
endif()

if(WIN32)
    set_target_properties(live_photo_jni PROPERTIES PREFIX "")
endif()
