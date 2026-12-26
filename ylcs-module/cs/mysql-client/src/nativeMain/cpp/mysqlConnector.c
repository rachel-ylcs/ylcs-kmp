#include <stdlib.h>
#include <string.h>
#include <mysql.h>
#include "mysqlConnector.h"

struct cm_cell {
    unsigned long length;
    my_bool is_null, error;
    unsigned char bytes[256];
};

int cm_initialize(void) { return mysql_library_init(0, NULL, NULL); }
int cm_thread_begin(void) { return mysql_thread_init(); }
void cm_thread_finish(void) { mysql_thread_end(); }
void *cm_init(void) { return mysql_init(NULL); }
void cm_close(void *conn) { mysql_close(conn); }
unsigned int cm_errno(void *conn) { return mysql_errno(conn); }
const char *cm_error(void *conn) { return mysql_error(conn); }
const char *cm_state(void *conn) { return mysql_sqlstate(conn); }
int cm_command(void *conn, const char *sql, unsigned long bytes) { return mysql_real_query(conn, sql, bytes); }
unsigned int cm_command_columns(void *conn) { return mysql_field_count(conn); }
unsigned long long cm_command_affected(void *conn) { return mysql_affected_rows(conn); }
unsigned long long cm_command_id(void *conn) { return mysql_insert_id(conn); }
int cm_command_more(void *conn) { return mysql_more_results(conn); }

int cm_configure(void *conn, unsigned int connect_timeout,
                               unsigned int command_timeout, int tls, const char *ca) {
    const unsigned int disabled = 0, tcp = MYSQL_PROTOCOL_TCP;
    const my_bool enforce = tls != 0, verify = tls == 2;
    if (mysql_options(conn, MYSQL_OPT_CONNECT_TIMEOUT, &connect_timeout) || mysql_options(conn, MYSQL_SET_CHARSET_NAME, "utf8mb4") ||
        mysql_options(conn, MYSQL_OPT_LOCAL_INFILE, &disabled) || mysql_options(conn, MYSQL_OPT_PROTOCOL, &tcp) ||
        mysql_options(conn, MYSQL_OPT_READ_TIMEOUT, &command_timeout) || mysql_options(conn, MYSQL_OPT_WRITE_TIMEOUT, &command_timeout) ||
        mysql_options(conn, MYSQL_OPT_SSL_VERIFY_SERVER_CERT, &verify) || mysql_options(conn, MYSQL_OPT_SSL_ENFORCE, &enforce)) return -1;
    if (ca && mysql_options(conn, MYSQL_OPT_SSL_CA, ca)) return -1;
    return 0;
}

int cm_connect(void *conn, const char *host, unsigned int port,
                             const char *user, const char *password, const char *database) {
    return mysql_real_connect(conn, host, user, password, database, port, NULL, 0) ? 0 : -1;
}
int cm_tls_active(void *conn) { return mysql_get_ssl_cipher(conn) != NULL; }

void *cm_statement(void *conn) { return mysql_stmt_init(conn); }
int cm_prepare(void *stmt, const char *sql, unsigned long bytes) { return mysql_stmt_prepare(stmt, sql, bytes); }
unsigned long cm_parameter_count(void *stmt) { return mysql_stmt_param_count(stmt); }
cm_bind *cm_binds(unsigned int count) { return (cm_bind *)calloc(count, sizeof(cm_bind)); }
cm_cell *cm_cells(unsigned int count) { return (cm_cell *)calloc(count, sizeof(cm_cell)); }
void cm_free(void *p) { free(p); }
void cm_bind_parameter(cm_bind *bind, unsigned int index, int type, void *value,
                                     unsigned long size, char is_unsigned) {
    bind[index].buffer_type = type;
    bind[index].buffer = value;
    bind[index].buffer_length = size;
    bind[index].is_unsigned = is_unsigned;
}
int cm_bind_parameters(void *stmt, cm_bind *bind) { return mysql_stmt_bind_param(stmt, bind); }
int cm_execute(void *stmt) { return mysql_stmt_execute(stmt); }
unsigned int cm_columns(void *stmt) { return mysql_stmt_field_count(stmt); }
void *cm_metadata(void *stmt) { return mysql_stmt_result_metadata(stmt); }
void cm_free_metadata(void *meta) { mysql_free_result(meta); }
cm_field *cm_column(void *meta, unsigned int index) { return mysql_fetch_field_direct(meta, index); }
const char *cm_column_name(const cm_field *field) { return field->name; }
int cm_column_type(const cm_field *field) { return field->type; }
unsigned int cm_column_flags(const cm_field *field) { return field->flags; }
unsigned int cm_column_charset(const cm_field *field) { return field->charsetnr; }
void cm_bind_cell(cm_bind *bind, cm_cell *cells, unsigned int index, int type) {
    cm_cell *cell = &cells[index];
    bind[index].buffer_type = type;
    bind[index].buffer = cell->bytes;
    bind[index].buffer_length = sizeof(cell->bytes);
    bind[index].length = &cell->length;
    bind[index].is_null = &cell->is_null;
    bind[index].error = &cell->error;
}
int cm_bind_columns(void *stmt, cm_bind *bind) { return mysql_stmt_bind_result(stmt, bind); }
int cm_fetch(void *stmt) { return mysql_stmt_fetch(stmt); }
void cm_free_rows(void *stmt) { mysql_stmt_free_result(stmt); }
int cm_null(const cm_cell *cells, unsigned int index) { return cells[index].is_null; }
unsigned long cm_size(const cm_cell *cells, unsigned int index) { return cells[index].length; }
int cm_copy(void *stmt, const cm_bind *bind, const cm_cell *cells, unsigned int index,
                          unsigned char *target, unsigned long size) {
    if (size <= sizeof(cells[index].bytes) && !cells[index].error) {
        memcpy(target, cells[index].bytes, size);
        return 0;
    }
    cm_bind column = {0};
    column.buffer_type = bind[index].buffer_type;
    column.buffer = target;
    column.buffer_length = size;
    return mysql_stmt_fetch_column(stmt, &column, index, 0);
}
unsigned long long cm_affected(void *stmt) { return mysql_stmt_affected_rows(stmt); }
unsigned long long cm_insert_id(void *stmt) { return mysql_stmt_insert_id(stmt); }
int cm_more_results(void *stmt) { return mysql_stmt_more_results(stmt); }
unsigned int cm_stmt_errno(void *stmt) { return mysql_stmt_errno(stmt); }
const char *cm_stmt_error(void *stmt) { return mysql_stmt_error(stmt); }
const char *cm_stmt_state(void *stmt) { return mysql_stmt_sqlstate(stmt); }
void cm_stmt_close(void *stmt) { mysql_stmt_close(stmt); }
