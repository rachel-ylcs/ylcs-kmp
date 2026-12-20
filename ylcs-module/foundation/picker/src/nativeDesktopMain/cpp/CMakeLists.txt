cmake_minimum_required(VERSION 3.20)
project(rachel_picker LANGUAGES C)

if(APPLE)
    enable_language(OBJC)
    set_source_files_properties(picker.c PROPERTIES LANGUAGE OBJC)
endif()

unset(SDL_SOURCE_ROOT CACHE)
find_path(SDL_SOURCE_ROOT include/SDL3/SDL_dialog.h PATHS ${RACHEL_CPP_SOURCE_DIRS} NO_DEFAULT_PATH NO_CMAKE_FIND_ROOT_PATH REQUIRED)

set(SDL_SHARED OFF CACHE BOOL "" FORCE)
set(SDL_STATIC ON CACHE BOOL "" FORCE)
set(SDL_TEST_LIBRARY OFF CACHE BOOL "" FORCE)
set(SDL_TESTS OFF CACHE BOOL "" FORCE)
set(SDL_EXAMPLES OFF CACHE BOOL "" FORCE)
set(SDL_UNIX_CONSOLE_BUILD ON CACHE BOOL "" FORCE)
foreach(feature VIDEO RENDER GPU AUDIO CAMERA JOYSTICK HAPTIC HIDAPI POWER SENSOR TRAY)
    set(SDL_${feature} OFF CACHE BOOL "" FORCE)
endforeach()
set(SDL_DIALOG ON CACHE BOOL "" FORCE)
# SDL checks its ELF export script even when only its static library is built.
# The archive-only CMake toolchain cannot perform that shared-library probe.
set(HAVE_WL_VERSION_SCRIPT TRUE)
add_subdirectory("${SDL_SOURCE_ROOT}" "${CMAKE_CURRENT_BINARY_DIR}/sdl")
set_target_properties(SDL3-static PROPERTIES ARCHIVE_OUTPUT_DIRECTORY "${CMAKE_CURRENT_BINARY_DIR}/sdl-archives")
if(MINGW AND CMAKE_C_COMPILER_ID STREQUAL "Clang")
    set_target_properties(SDL3-static PROPERTIES CXX_SCAN_FOR_MODULES OFF)
    target_compile_definitions(SDL3-static PRIVATE "$<$<COMPILE_LANGUAGE:CXX>:__MINGW_FORCE_SYS_INTRINS>")
endif()
# SDL bundles its own GameInput header, which needs the WinRT APP_LOCAL_DEVICE_ID type that the
# Kotlin/Native MinGW sysroot does not provide.
if(MINGW)
    target_compile_options(SDL3-static PRIVATE -include "${CMAKE_CURRENT_SOURCE_DIR}/mingw-gameinput-compat.h")
endif()

add_library(picker_bridge OBJECT picker.c)
target_link_libraries(picker_bridge PRIVATE SDL3::Headers)

# Resolve SDL references inside one relocatable object, then expose only the Picker C API.
# A Native Compose application may also link its own, full SDL window implementation.
set(picker_object "${CMAKE_CURRENT_BINARY_DIR}/picker-private.o")
set(picker_archive "${CMAKE_ARCHIVE_OUTPUT_DIRECTORY}/librachel_picker_sdl.a")
if(APPLE)
    set(private_link "${CMAKE_C_COMPILER}" -r -nostdlib
        -arch "${CMAKE_OSX_ARCHITECTURES}" "-mmacosx-version-min=${CMAKE_OSX_DEPLOYMENT_TARGET}"
        -Wl,-exported_symbol,_rachel_picker_show_dialog -Wl,-exported_symbol,_rachel_picker_error
        -o "${picker_object}" $<TARGET_OBJECTS:picker_bridge> $<TARGET_FILE:SDL3-static>)
else()
    if(NOT WIN32 AND DEFINED ENV{RACHEL_HOST_OBJCOPY})
        get_filename_component(llvm_bin "${CMAKE_C_COMPILER}" DIRECTORY)
        set(picker_ld "${llvm_bin}/ld.lld.exe")
        set(picker_objcopy "$ENV{RACHEL_HOST_OBJCOPY}")
    else()
        if(WIN32)
            set(binutils "${CMAKE_SYSROOT}/bin")
            set(tool_prefix "")
        else()
            set(binutils "${CMAKE_C_COMPILER_EXTERNAL_TOOLCHAIN}/bin")
            set(tool_prefix "${CMAKE_C_COMPILER_TARGET}-")
        endif()
        find_program(picker_ld NAMES "${tool_prefix}ld" PATHS "${binutils}" NO_DEFAULT_PATH NO_CMAKE_FIND_ROOT_PATH REQUIRED)
        find_program(picker_objcopy NAMES "${tool_prefix}objcopy" PATHS "${binutils}" NO_DEFAULT_PATH NO_CMAKE_FIND_ROOT_PATH REQUIRED)
    endif()
    set(picker_linked "${CMAKE_CURRENT_BINARY_DIR}/picker-linked.o")
    set(private_link "${picker_ld}" -r -o "${picker_linked}" $<TARGET_OBJECTS:picker_bridge> $<TARGET_FILE:SDL3-static>
        COMMAND "${picker_objcopy}" --keep-global-symbol=rachel_picker_show_dialog --keep-global-symbol=rachel_picker_error
        "${picker_linked}" "${picker_object}")
endif()

add_custom_command(OUTPUT "${picker_archive}"
    COMMAND ${private_link}
    COMMAND "${CMAKE_AR}" rcs "${picker_archive}" "${picker_object}"
    DEPENDS picker_bridge $<TARGET_OBJECTS:picker_bridge> SDL3-static
    COMMAND_EXPAND_LISTS VERBATIM)
add_custom_target(picker_sdl ALL DEPENDS "${picker_archive}")
