#include <stdlib.h>
#include <string.h>
#include <mysql.h>
#include "mysqlConnector.h"

struct cm_cell {
    unsigned long length;
    my_bool is_null, error;
    union {
        unsigned char bytes[256];
        unsigned long long integer;
        float single;
        double real;
    } value;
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
const cm_field *cm_result_fields(void *stmt) { return mariadb_stmt_fetch_fields(stmt); }
const cm_field *cm_column(const cm_field *fields, unsigned int index) { return &fields[index]; }
const char *cm_column_name(const cm_field *field) { return field->name; }
int cm_column_type(const cm_field *field) { return field->type; }
unsigned long cm_column_length(const cm_field *field) { return field->length; }
unsigned int cm_column_flags(const cm_field *field) { return field->flags; }
unsigned int cm_column_charset(const cm_field *field) { return field->charsetnr; }
void cm_bind_cell(cm_bind *bind, cm_cell *cells, unsigned int index, int type, int is_unsigned) {
    cm_cell *cell = &cells[index];
    cell->length = 0;
    cell->is_null = 0;
    cell->error = 0;
    bind[index].buffer_type = type;
    bind[index].buffer = &cell->value;
    bind[index].buffer_length = sizeof(cell->value.bytes);
    bind[index].is_unsigned = is_unsigned;
    bind[index].length = &cell->length;
    bind[index].is_null = &cell->is_null;
    bind[index].error = &cell->error;
}
int cm_bind_columns(void *stmt, cm_bind *bind) { return mysql_stmt_bind_result(stmt, bind); }
int cm_fetch(void *stmt) { return mysql_stmt_fetch(stmt); }
void cm_free_rows(void *stmt) { mysql_stmt_free_result(stmt); }
int cm_null(const cm_cell *cells, unsigned int index) { return cells[index].is_null; }
int cm_cell_error(const cm_cell *cells, unsigned int index) { return cells[index].error; }
unsigned long cm_size(const cm_cell *cells, unsigned int index) { return cells[index].length; }
unsigned long long cm_integer(const cm_cell *cells, unsigned int index) { return cells[index].value.integer; }
float cm_float(const cm_cell *cells, unsigned int index) { return cells[index].value.single; }
double cm_double(const cm_cell *cells, unsigned int index) { return cells[index].value.real; }
int cm_bit(const cm_cell *cells, unsigned int index) {
    const cm_cell *cell = &cells[index];
    for (unsigned long i = 0; i < cell->length && i < sizeof(cell->value.bytes); ++i) {
        if (cell->value.bytes[i] != 0) return 1;
    }
    return 0;
}
int cm_copy(void *stmt, const cm_bind *bind, const cm_cell *cells, unsigned int index,
                          unsigned char *target, unsigned long size) {
    if (size <= sizeof(cells[index].value.bytes) && !cells[index].error) {
        memcpy(target, cells[index].value.bytes, size);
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
