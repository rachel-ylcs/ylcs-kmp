cmake_minimum_required(VERSION 3.22)

set(mariadb_source_dir "${CMAKE_CURRENT_LIST_DIR}/mariadb-connector-c")
if(NOT EXISTS "${mariadb_source_dir}/CMakeLists.txt")
    message(FATAL_ERROR
        "MariaDB Connector/C submodule is missing. Run from the repository root:\n"
        "  git submodule update --init -- ylcs-module/cs/mysql-client/src/nativeMain/cpp/mariadb-connector-c")
endif()

project(rachel_mysql_connector LANGUAGES C)
set(mariadb_binary_dir "${CMAKE_CURRENT_BINARY_DIR}/mariadb-connector-c")

set(WITH_UNIT_TESTS OFF CACHE BOOL "" FORCE)
set(WITH_CURL OFF CACHE BOOL "" FORCE)
set(WITH_EXTERNAL_ZLIB OFF CACHE BOOL "" FORCE)
set(WITH_ICONV OFF CACHE BOOL "" FORCE)
set(CLIENT_PLUGIN_ZSTD OFF CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_AUTH_GSSAPI_CLIENT OFF CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_CLIENT_ED25519 STATIC CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_DIALOG STATIC CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_CACHING_SHA2_PASSWORD STATIC CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_SHA256_PASSWORD STATIC CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_PARSEC STATIC CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_MYSQL_CLEAR_PASSWORD STATIC CACHE STRING "" FORCE)
set(CLIENT_PLUGIN_PVIO_SHMEM STATIC CACHE STRING "" FORCE)

function(add_bundled_tls source_dir)
    if(NOT EXISTS "${source_dir}/CMakeLists.txt")
        message(FATAL_ERROR
            "AWS-LC submodule is missing. Run from the repository root:\n"
            "  git submodule update --init -- ylcs-module/cs/mysql-client/src/nativeMain/cpp/aws-lc")
    endif()

    set(CMAKE_POLICY_DEFAULT_CMP0077 NEW)
    set(CMAKE_ASM_COMPILER "${CMAKE_C_COMPILER}")
    set(CMAKE_ASM_COMPILER_TARGET "${CMAKE_C_COMPILER_TARGET}")
    # Clang's integrated assembler uses the target and sysroot without a GCC toolchain.
    set(CMAKE_ASM_COMPILER_EXTERNAL_TOOLCHAIN "")
    if(CMAKE_SYSTEM_NAME STREQUAL "OHOS")
        # The SDK injects --gcc-toolchain even though its Clang uses the OHOS sysroot.
        # AWS-LC treats warnings as errors in compiler feature probes.
        string(APPEND CMAKE_C_FLAGS " -Wno-unused-command-line-argument")
        string(APPEND CMAKE_CXX_FLAGS " -Wno-unused-command-line-argument")
    endif()
    set(BUILD_SHARED_LIBS OFF)
    set(BUILD_TESTING OFF)
    set(BUILD_TOOL OFF)
    set(DISABLE_PERL ON)
    set(DISABLE_GO ON)
    set(ENABLE_SOURCE_MODIFICATION OFF)
    # AWS-LC caches this legacy shared-library option and warns on the next configure.
    unset(ENABLE_PRE_SONAME_BUILD CACHE)
    add_subdirectory("${source_dir}" "${CMAKE_CURRENT_BINARY_DIR}/aws-lc" EXCLUDE_FROM_ALL)
endfunction()

if(WIN32)
    set(WITH_SSL SCHANNEL CACHE STRING "" FORCE)
    # The Kotlin/Native toolchain's compile-only probes cannot detect missing POSIX symbols.
    foreach(feature IN ITEMS HAVE_DLERROR HAVE_DLOPEN HAVE_FCNTL HAVE_NL_LANGINFO HAVE_POLL HAVE_GETPWUID HAVE_CUSERID)
        set(${feature} OFF CACHE INTERNAL "" FORCE)
    endforeach()
elseif(APPLE)
    set(WITH_SSL OPENSSL CACHE STRING "" FORCE)
    set(OPENSSL_USE_STATIC_LIBS TRUE)
    find_package(OpenSSL REQUIRED)
    foreach(archive IN ITEMS "${OPENSSL_SSL_LIBRARY}" "${OPENSSL_CRYPTO_LIBRARY}")
        if(NOT archive MATCHES "\\.a$")
            message(FATAL_ERROR "MySQL Native requires target-specific static OpenSSL archives: ${archive}")
        endif()
    endforeach()
    set(tls_archives "${OPENSSL_SSL_LIBRARY}" "${OPENSSL_CRYPTO_LIBRARY}")
    set(tls_dependencies ${tls_archives})
else()
    set(aws_lc_source_dir "${CMAKE_CURRENT_LIST_DIR}/aws-lc")
    add_bundled_tls("${aws_lc_source_dir}")

    # Use Connector/C's OpenSSL API backend with the target-built AWS-LC archives.
    set(WITH_SSL OPENSSL CACHE STRING "" FORCE)
    set(OPENSSL_FOUND TRUE)
    set(OPENSSL_INCLUDE_DIR "${aws_lc_source_dir}/include")
    set(OPENSSL_SSL_LIBRARY ssl)
    set(OPENSSL_CRYPTO_LIBRARY crypto)
    set(OPENSSL_VERSION "compatible AWS-LC")
    set(tls_archives "$<TARGET_FILE:ssl>" "$<TARGET_FILE:crypto>")
    set(tls_dependencies ssl crypto)
endif()

# Limit Connector/C to its built-in plugins. Unknown plugins must fail without a filesystem lookup.
function(disable_external_plugins binary_dir)
    set(plugin_source "${binary_dir}/libmariadb/ma_client_plugin.c")
    file(READ "${plugin_source}" contents)
    set(marker "this build only supports built-in plugins")
    string(FIND "${contents}" "${marker}" patched)
    if(patched GREATER_EQUAL 0)
        return()
    endif()
    set(signature "mysql_load_plugin_v(MYSQL *mysql, const char *name, int type,\n                    int argc, va_list args)\n{\n")
    set(next_function "}\n\n\n/* see <mysql/client_plugin.h> for a full description */\nstruct st_mysql_client_plugin * STDCALL\nmysql_load_plugin(")
    string(FIND "${contents}" "${signature}" begin)
    string(FIND "${contents}" "${next_function}" end)
    if(begin LESS 0 OR end LESS begin)
        message(FATAL_ERROR "Connector/C plugin loader source does not match the pinned version")
    endif()
    string(SUBSTRING "${contents}" 0 ${begin} before)
    string(SUBSTRING "${contents}" ${end} -1 after)
    file(WRITE "${plugin_source}" "${before}${signature}  (void)type;\n  (void)argc;\n  (void)args;\n  my_set_error(mysql, CR_AUTH_PLUGIN_CANNOT_LOAD, SQLSTATE_UNKNOWN,\n               ER(CR_AUTH_PLUGIN_CANNOT_LOAD), name, \"${marker}\");\n  return NULL;\n${after}")
endfunction()

function(add_connector source_dir binary_dir)
    # Connector/C looks up its bundled zlib headers relative to its project root.
    set(CMAKE_SOURCE_DIR "${source_dir}")
    set(CMAKE_BINARY_DIR "${binary_dir}")
    # The upstream CMake project initializes its docs submodule when it finds Git.
    set(GIT_EXECUTABLE "")
    set(Git_FIND_QUIETLY TRUE)
    add_subdirectory("${source_dir}" "${binary_dir}" EXCLUDE_FROM_ALL)
    disable_external_plugins("${binary_dir}")
endfunction()

add_connector("${mariadb_source_dir}" "${mariadb_binary_dir}")

if(MINGW)
    foreach(source IN ITEMS ma_schannel.c schannel.c schannel_certs.c)
        set_property(SOURCE "${mariadb_source_dir}/libmariadb/secure/${source}" TARGET_DIRECTORY mariadb_obj
            APPEND PROPERTY COMPILE_OPTIONS "-include;${CMAKE_CURRENT_LIST_DIR}/schannelCompat.h")
    endforeach()
endif()

add_library(rachel_mysql_connector STATIC
    "${CMAKE_CURRENT_LIST_DIR}/mysqlConnector.c"
    $<TARGET_OBJECTS:mariadb_obj>
    $<TARGET_OBJECTS:ed25519_ref10>
)
target_include_directories(rachel_mysql_connector PRIVATE
    "${CMAKE_CURRENT_LIST_DIR}/../cinterop"
    "${mariadb_source_dir}/include"
    "${mariadb_binary_dir}/include"
)

if(NOT WIN32)
    set_target_properties(rachel_mysql_connector PROPERTIES OUTPUT_NAME rachel_mysql_connector_objects)
    set(archive "${CMAKE_ARCHIVE_OUTPUT_DIRECTORY}/librachel_mysql_connector.a")
    if(APPLE)
        add_custom_command(OUTPUT "${archive}"
            COMMAND /usr/bin/libtool -static -o "${archive}" "$<TARGET_FILE:rachel_mysql_connector>" ${tls_archives}
            DEPENDS rachel_mysql_connector ${tls_dependencies}
            VERBATIM
        )
    else()
        list(JOIN tls_archives "\nADDLIB " tls_mri)
        file(GENERATE OUTPUT "${CMAKE_CURRENT_BINARY_DIR}/merge.mri" CONTENT
            "CREATE ${archive}\nADDLIB $<TARGET_FILE:rachel_mysql_connector>\nADDLIB ${tls_mri}\nSAVE\nEND\n")
        add_custom_command(OUTPUT "${archive}"
            COMMAND "${CMAKE_COMMAND}" "-DAR=${CMAKE_AR}" "-DMRI=${CMAKE_CURRENT_BINARY_DIR}/merge.mri" -P "${CMAKE_CURRENT_LIST_DIR}/MergeArchives.cmake"
            DEPENDS rachel_mysql_connector ${tls_dependencies} "${CMAKE_CURRENT_BINARY_DIR}/merge.mri"
            VERBATIM
        )
    endif()
    add_custom_target(rachel_mysql_connector_bundle ALL DEPENDS "${archive}")
endif()
