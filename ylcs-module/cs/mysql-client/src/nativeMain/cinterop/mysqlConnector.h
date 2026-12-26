#ifndef RACHEL_MYSQL_CONNECTOR_H
#define RACHEL_MYSQL_CONNECTOR_H

#include <stdint.h>
#include <stdlib.h>
#include <string.h>
#ifdef _WIN32
#include <windows.h>
#else
#include <dlfcn.h>
#endif

/* Public Connector/C 3.x ABI. MYSQL, MYSQL_STMT and MYSQL_RES stay opaque.
 * The two layouts below mirror the public MYSQL_BIND and MYSQL_FIELD declarations.
 * See https://github.com/mariadb-corporation/mariadb-connector-c/tree/v3.4.8/include
 */
typedef struct cm_bind cm_bind;
typedef struct cm_field {
    char *strings[7];
    unsigned long length, max_length;
    unsigned int string_lengths[7];
    unsigned int flags, decimals, charset;
    int type;
    void *extension;
} cm_field;

struct cm_bind {
    unsigned long *length;
    char *is_null;
    void *buffer;
    char *error;
    void *row_or_indicator;
    void (*store_param)(void *, cm_bind *);
    void (*fetch_result)(cm_bind *, cm_field *, unsigned char **);
    void (*skip_result)(cm_bind *, cm_field *, unsigned char **);
    unsigned long buffer_length, offset, length_value;
    unsigned int flags, pack_length;
    int type;
    char error_value, is_unsigned, long_data_used, is_null_value;
    void *extension;
};

typedef struct cm_cell {
    unsigned long length;
    char is_null, error;
    unsigned char bytes[256];
} cm_cell;

#define CM_API(X) \
    X(unsigned long, mysql_get_client_version, (void)) \
    X(int, mysql_server_init, (int, char **, char **)) \
    X(char, mysql_thread_init, (void)) \
    X(void, mysql_thread_end, (void)) \
    X(void *, mysql_init, (void *)) \
    X(int, mysql_options, (void *, int, const void *)) \
    X(void *, mysql_real_connect, (void *, const char *, const char *, const char *, const char *, unsigned int, const char *, unsigned long)) \
    X(const char *, mysql_get_ssl_cipher, (void *)) \
    X(void, mysql_close, (void *)) \
    X(unsigned int, mysql_errno, (void *)) \
    X(const char *, mysql_error, (void *)) \
    X(const char *, mysql_sqlstate, (void *)) \
    X(int, mysql_real_query, (void *, const char *, unsigned long)) \
    X(unsigned int, mysql_field_count, (void *)) \
    X(unsigned long long, mysql_affected_rows, (void *)) \
    X(unsigned long long, mysql_insert_id, (void *)) \
    X(char, mysql_more_results, (void *)) \
    X(void *, mysql_stmt_init, (void *)) \
    X(int, mysql_stmt_prepare, (void *, const char *, unsigned long)) \
    X(unsigned long, mysql_stmt_param_count, (void *)) \
    X(char, mysql_stmt_bind_param, (void *, cm_bind *)) \
    X(int, mysql_stmt_execute, (void *)) \
    X(unsigned int, mysql_stmt_field_count, (void *)) \
    X(void *, mysql_stmt_result_metadata, (void *)) \
    X(cm_field *, mysql_fetch_field_direct, (void *, unsigned int)) \
    X(void, mysql_free_result, (void *)) \
    X(char, mysql_stmt_bind_result, (void *, cm_bind *)) \
    X(int, mysql_stmt_fetch, (void *)) \
    X(int, mysql_stmt_fetch_column, (void *, cm_bind *, unsigned int, unsigned long)) \
    X(char, mysql_stmt_free_result, (void *)) \
    X(unsigned long long, mysql_stmt_affected_rows, (void *)) \
    X(unsigned long long, mysql_stmt_insert_id, (void *)) \
    X(char, mysql_stmt_more_results, (void *)) \
    X(unsigned int, mysql_stmt_errno, (void *)) \
    X(const char *, mysql_stmt_error, (void *)) \
    X(const char *, mysql_stmt_sqlstate, (void *)) \
    X(char, mysql_stmt_close, (void *))

typedef struct cm_driver {
    void *library;
#define CM_DECL(result, name, args) result (*name) args;
    CM_API(CM_DECL)
#undef CM_DECL
} cm_driver;

static inline void *cm_load_library(const char *path) {
#ifdef _WIN32
    if (!path) return (void *)LoadLibraryExW(L"libmariadb.dll", NULL, LOAD_LIBRARY_SEARCH_DEFAULT_DIRS);
    int count = MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, path, -1, NULL, 0);
    if (count <= 0) return NULL;
    wchar_t *wide = (wchar_t *)malloc((size_t)count * sizeof(wchar_t));
    if (!wide) return NULL;
    MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, path, -1, wide, count);
    void *library = (void *)LoadLibraryExW(wide, NULL, LOAD_LIBRARY_SEARCH_DEFAULT_DIRS);
    free(wide);
    return library;
#elif defined(__APPLE__)
    if (path) return dlopen(path, RTLD_LOCAL | RTLD_NOW);
    void *library = dlopen("libmariadb.3.dylib", RTLD_LOCAL | RTLD_NOW);
    return library ? library : dlopen("libmariadb.dylib", RTLD_LOCAL | RTLD_NOW);
#else
    if (path) return dlopen(path, RTLD_LOCAL | RTLD_NOW);
    void *library = dlopen("libmariadb.so.3", RTLD_LOCAL | RTLD_NOW);
    return library ? library : dlopen("libmariadb.so", RTLD_LOCAL | RTLD_NOW);
#endif
}

static inline void cm_unload_library(void *library) {
#ifdef _WIN32
    FreeLibrary((HMODULE)library);
#else
    dlclose(library);
#endif
}

static inline void *cm_symbol(void *library, const char *name) {
#ifdef _WIN32
    return (void *)GetProcAddress((HMODULE)library, name);
#else
    return dlsym(library, name);
#endif
}

static inline cm_driver *cm_load(const char *path) {
    void *library = cm_load_library(path);
    if (!library) return NULL;
    cm_driver *driver = (cm_driver *)calloc(1, sizeof(cm_driver));
    if (!driver) {
        cm_unload_library(library);
        return NULL;
    }
    driver->library = library;
#define CM_LOAD(result, name, args) \
    do { \
        void *symbol = cm_symbol(library, #name); \
        if (!symbol) goto failed; \
        memcpy(&driver->name, &symbol, sizeof(symbol)); \
    } while (0);
    CM_API(CM_LOAD)
#undef CM_LOAD
    unsigned long version = driver->mysql_get_client_version();
    if (version < 30300 || version >= 40000 || driver->mysql_server_init(0, NULL, NULL)) goto failed;
    return driver;
failed:
    free(driver);
    cm_unload_library(library);
    return NULL;
}

static inline int cm_thread_begin(cm_driver *d) { return d->mysql_thread_init(); }
static inline void cm_thread_finish(cm_driver *d) { d->mysql_thread_end(); }
static inline void *cm_init(cm_driver *d) { return d->mysql_init(NULL); }
static inline void cm_close(cm_driver *d, void *conn) { d->mysql_close(conn); }
static inline unsigned int cm_errno(cm_driver *d, void *conn) { return d->mysql_errno(conn); }
static inline const char *cm_error(cm_driver *d, void *conn) { return d->mysql_error(conn); }
static inline const char *cm_state(cm_driver *d, void *conn) { return d->mysql_sqlstate(conn); }
static inline int cm_command(cm_driver *d, void *conn, const char *sql, unsigned long bytes) { return d->mysql_real_query(conn, sql, bytes); }
static inline unsigned int cm_command_columns(cm_driver *d, void *conn) { return d->mysql_field_count(conn); }
static inline unsigned long long cm_command_affected(cm_driver *d, void *conn) { return d->mysql_affected_rows(conn); }
static inline unsigned long long cm_command_id(cm_driver *d, void *conn) { return d->mysql_insert_id(conn); }
static inline int cm_command_more(cm_driver *d, void *conn) { return d->mysql_more_results(conn); }

static inline int cm_configure(cm_driver *d, void *conn, unsigned int connect_timeout,
                               unsigned int command_timeout, int tls, const char *ca, const char *plugins) {
    const unsigned int disabled = 0, tcp = 1;
    const char enforce = tls != 0, verify = tls == 2;
    /* Connector/C mysql_option values for TCP, utf8mb4, timeouts, local files and TLS. */
    if (d->mysql_options(conn, 0, &connect_timeout) || d->mysql_options(conn, 7, "utf8mb4") ||
        d->mysql_options(conn, 8, &disabled) || d->mysql_options(conn, 9, &tcp) ||
        d->mysql_options(conn, 11, &command_timeout) || d->mysql_options(conn, 12, &command_timeout) ||
        d->mysql_options(conn, 21, &verify) || d->mysql_options(conn, 38, &enforce)) return -1;
    if (ca && d->mysql_options(conn, 27, ca)) return -1;
    if (plugins && d->mysql_options(conn, 22, plugins)) return -1;
    return 0;
}

static inline int cm_connect(cm_driver *d, void *conn, const char *host, unsigned int port,
                             const char *user, const char *password, const char *database) {
    return d->mysql_real_connect(conn, host, user, password, database, port, NULL, 0) ? 0 : -1;
}
static inline int cm_tls_active(cm_driver *d, void *conn) { return d->mysql_get_ssl_cipher(conn) != NULL; }

static inline void *cm_statement(cm_driver *d, void *conn) { return d->mysql_stmt_init(conn); }
static inline int cm_prepare(cm_driver *d, void *stmt, const char *sql, unsigned long bytes) { return d->mysql_stmt_prepare(stmt, sql, bytes); }
static inline unsigned long cm_parameter_count(cm_driver *d, void *stmt) { return d->mysql_stmt_param_count(stmt); }
static inline cm_bind *cm_binds(unsigned int count) { return (cm_bind *)calloc(count, sizeof(cm_bind)); }
static inline cm_cell *cm_cells(unsigned int count) { return (cm_cell *)calloc(count, sizeof(cm_cell)); }
static inline void cm_free(void *p) { free(p); }
static inline void cm_bind_parameter(cm_bind *bind, unsigned int index, int type, void *value,
                                     unsigned long size, char is_unsigned) {
    bind[index].type = type;
    bind[index].buffer = value;
    bind[index].buffer_length = size;
    bind[index].is_unsigned = is_unsigned;
}
static inline int cm_bind_parameters(cm_driver *d, void *stmt, cm_bind *bind) { return d->mysql_stmt_bind_param(stmt, bind); }
static inline int cm_execute(cm_driver *d, void *stmt) { return d->mysql_stmt_execute(stmt); }
static inline unsigned int cm_columns(cm_driver *d, void *stmt) { return d->mysql_stmt_field_count(stmt); }
static inline void *cm_metadata(cm_driver *d, void *stmt) { return d->mysql_stmt_result_metadata(stmt); }
static inline void cm_free_metadata(cm_driver *d, void *meta) { d->mysql_free_result(meta); }
static inline cm_field *cm_column(cm_driver *d, void *meta, unsigned int index) { return d->mysql_fetch_field_direct(meta, index); }
static inline const char *cm_column_name(const cm_field *field) { return field->strings[0]; }
static inline int cm_column_type(const cm_field *field) { return field->type; }
static inline unsigned int cm_column_flags(const cm_field *field) { return field->flags; }
static inline unsigned int cm_column_charset(const cm_field *field) { return field->charset; }
static inline void cm_bind_cell(cm_bind *bind, cm_cell *cells, unsigned int index, int type) {
    cm_cell *cell = &cells[index];
    bind[index].type = type;
    bind[index].buffer = cell->bytes;
    bind[index].buffer_length = sizeof(cell->bytes);
    bind[index].length = &cell->length;
    bind[index].is_null = &cell->is_null;
    bind[index].error = &cell->error;
}
static inline int cm_bind_columns(cm_driver *d, void *stmt, cm_bind *bind) { return d->mysql_stmt_bind_result(stmt, bind); }
static inline int cm_fetch(cm_driver *d, void *stmt) { return d->mysql_stmt_fetch(stmt); }
static inline void cm_free_rows(cm_driver *d, void *stmt) { d->mysql_stmt_free_result(stmt); }
static inline int cm_null(const cm_cell *cells, unsigned int index) { return cells[index].is_null; }
static inline unsigned long cm_size(const cm_cell *cells, unsigned int index) { return cells[index].length; }
static inline int cm_copy(cm_driver *d, void *stmt, const cm_bind *bind, const cm_cell *cells, unsigned int index,
                          unsigned char *target, unsigned long size) {
    if (size <= sizeof(cells[index].bytes) && !cells[index].error) {
        memcpy(target, cells[index].bytes, size);
        return 0;
    }
    cm_bind column = {0};
    column.type = bind[index].type;
    column.buffer = target;
    column.buffer_length = size;
    return d->mysql_stmt_fetch_column(stmt, &column, index, 0);
}
static inline unsigned long long cm_affected(cm_driver *d, void *stmt) { return d->mysql_stmt_affected_rows(stmt); }
static inline unsigned long long cm_insert_id(cm_driver *d, void *stmt) { return d->mysql_stmt_insert_id(stmt); }
static inline int cm_more_results(cm_driver *d, void *stmt) { return d->mysql_stmt_more_results(stmt); }
static inline unsigned int cm_stmt_errno(cm_driver *d, void *stmt) { return d->mysql_stmt_errno(stmt); }
static inline const char *cm_stmt_error(cm_driver *d, void *stmt) { return d->mysql_stmt_error(stmt); }
static inline const char *cm_stmt_state(cm_driver *d, void *stmt) { return d->mysql_stmt_sqlstate(stmt); }
static inline void cm_stmt_close(cm_driver *d, void *stmt) { d->mysql_stmt_close(stmt); }

#undef CM_API
#endif
