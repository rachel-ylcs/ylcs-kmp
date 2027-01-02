# WinRT projections are headers only. MinGW supplies all link libraries.
if(NOT EXISTS "${RACHEL_WINRT_SDK_ARCHIVE}")
    message(FATAL_ERROR "The verified C++/WinRT SDK package is missing. Run the Gradle build to prepare it.")
endif()
file(SHA256 "${RACHEL_WINRT_SDK_ARCHIVE}" SDK_SHA256)
string(SUBSTRING "${SDK_SHA256}" 0 12 SDK_ID)
set(SDK_DIR "${CMAKE_CURRENT_BINARY_DIR}/winrt-sdk-${SDK_ID}")
if(NOT EXISTS "${SDK_DIR}/ready")
    file(MAKE_DIRECTORY "${SDK_DIR}")
    file(ARCHIVE_EXTRACT INPUT "${RACHEL_WINRT_SDK_ARCHIVE}" DESTINATION "${SDK_DIR}"
        PATTERNS "c/Include/*/cppwinrt/*" "c/Include/*/shared/*" "c/Include/*/um/*")
endif()
file(GLOB WINDOWS_SDK_CPPWINRT "${SDK_DIR}/c/Include/*/cppwinrt")
unset(WINDOWS_CPPWINRT_INCLUDE CACHE)
find_path(WINDOWS_CPPWINRT_INCLUDE winrt/base.h PATHS ${WINDOWS_SDK_CPPWINRT} NO_DEFAULT_PATH NO_CMAKE_FIND_ROOT_PATH REQUIRED)
get_filename_component(SDK_INCLUDE "${WINDOWS_CPPWINRT_INCLUDE}" DIRECTORY)
if(NOT EXISTS "${SDK_INCLUDE}/shared/winerror.h" OR NOT EXISTS "${SDK_INCLUDE}/um/Windows.h")
    message(FATAL_ERROR "The downloaded C++/WinRT SDK is incomplete: ${SDK_INCLUDE}")
endif()
file(WRITE "${SDK_DIR}/ready" "${SDK_SHA256}\n")
target_include_directories(rachel_audio_objects SYSTEM PRIVATE "${WINDOWS_CPPWINRT_INCLUDE}")

if(MINGW)
    # Kotlin/Native's GCC 9 headers need a coroutine header and a C++17 view of the SDK.
    set(WINRT_COMPAT "${CMAKE_CURRENT_BINARY_DIR}/winrt-compat")
    file(MAKE_DIRECTORY "${WINRT_COMPAT}/winrt")
    if(NOT DEFINED CMAKE_TLS_CAINFO AND DEFINED ENV{CMAKE_TLS_CAINFO})
        set(CMAKE_TLS_CAINFO "$ENV{CMAKE_TLS_CAINFO}")
    endif()
    set(GCC_SOURCE "https://raw.githubusercontent.com/gcc-mirror/gcc/releases/gcc-10.5.0")
    file(DOWNLOAD "${GCC_SOURCE}/libstdc++-v3/include/std/coroutine" "${WINRT_COMPAT}/coroutine"
        EXPECTED_HASH SHA256=39a804b2bf474b8e14e66c97d5e0a7892cabb357d3313c97c782b4a7033ce4a8 TLS_VERIFY ON)
    file(DOWNLOAD "${GCC_SOURCE}/COPYING3" "${WINRT_COMPAT}/COPYING3"
        EXPECTED_HASH SHA256=8ceb4b9ee5adedde47b31e975c1d90c73ad27b6b165a1dcd80c7c545eb65b903 TLS_VERIFY ON)
    file(DOWNLOAD "${GCC_SOURCE}/COPYING.RUNTIME" "${WINRT_COMPAT}/COPYING.RUNTIME"
        EXPECTED_HASH SHA256=9d6b43ce4d8de0c878bf16b54d8e7a10d9bd42b75178153e3af6a815bdc90f74 TLS_VERIFY ON)
    file(READ "${WINDOWS_CPPWINRT_INCLUDE}/winrt/base.h" WINRT_BASE)
    string(REPLACE "#include <intrin.h>" "#include <sstream>\n#include <locale>\n#include <limits>\n#include <intrin.h>" WINRT_BASE "${WINRT_BASE}")
    set(WINRT_FLOAT_FORMAT "result = std::to_chars(std::begin(temp), std::end(temp), value, std::chars_format::general);")
    string(FIND "${WINRT_BASE}" "${WINRT_FLOAT_FORMAT}" WINRT_FLOAT_POSITION)
    if(WINRT_FLOAT_POSITION EQUAL -1)
        message(FATAL_ERROR "The installed C++/WinRT SDK needs its MinGW formatting compatibility checked")
    endif()
    string(REPLACE "${WINRT_FLOAT_FORMAT}" "std::wostringstream stream; stream.imbue(std::locale::classic()); stream.precision(std::numeric_limits<T>::max_digits10); stream << value; return hstring{stream.str()};" WINRT_BASE "${WINRT_BASE}")
    file(CONFIGURE OUTPUT "${WINRT_COMPAT}/winrt/base.h" CONTENT "@WINRT_BASE@" @ONLY)
    get_filename_component(WINDOWS_SDK_INCLUDE "${WINDOWS_CPPWINRT_INCLUDE}" DIRECTORY)
    target_include_directories(rachel_audio_objects SYSTEM BEFORE PRIVATE "${WINRT_COMPAT}")
    target_compile_definitions(rachel_audio_objects PRIVATE "$<$<COMPILE_LANGUAGE:CXX>:__cplusplus=201703L;__INTRIN_H_>")
    target_compile_options(rachel_audio_objects PRIVATE -fms-extensions -Wno-builtin-macro-redefined
        "SHELL:-idirafter \"${WINDOWS_SDK_INCLUDE}/um\""
        "SHELL:-idirafter \"${WINDOWS_SDK_INCLUDE}/shared\""
    )
endif()
