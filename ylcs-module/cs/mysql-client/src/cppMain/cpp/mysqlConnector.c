#include <stdlib.h>
#include <stdint.h>
#include <limits.h>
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

union cm_argument {
    unsigned long long integer;
    double floating;
};

struct cm_field_metadata {
    const char *name;
    unsigned int name_length, flags, charset;
    unsigned long length;
    enum enum_field_types type;
};

int cm_initialize(void) { return mysql_library_init(0, NULL, NULL); }
void *cm_init(void) { return mysql_init(NULL); }
void cm_close(void *conn) { mysql_close(conn); }
unsigned int cm_errno(void *conn) { return mysql_errno(conn); }
const char *cm_error(void *conn) { return mysql_error(conn); }
const char *cm_state(void *conn) { return mysql_sqlstate(conn); }
int cm_command(void *conn, const char *sql, unsigned long bytes) {
    if (mysql_real_query(conn, sql, bytes)) return CM_COMMAND_ERROR;
    if (mysql_field_count(conn)) return CM_COMMAND_ROWS;
    if (mysql_more_results(conn)) return CM_COMMAND_MULTIPLE;
    return CM_COMMAND_OK;
}
unsigned long long cm_command_affected(void *conn) { return mysql_affected_rows(conn); }
unsigned long long cm_command_id(void *conn) { return mysql_insert_id(conn); }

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
cm_bind_handle cm_binds(unsigned int count) { return calloc(count, sizeof(MYSQL_BIND)); }
cm_argument_handle cm_arguments(unsigned int count) { return calloc(count, sizeof(union cm_argument)); }
cm_cell_handle cm_cells(unsigned int count) { return calloc(count, sizeof(struct cm_cell)); }
void cm_free(void *p) { free(p); }
void cm_bind_parameter(cm_bind_handle bind, unsigned int index, int type, void *value,
                                     unsigned long size, char is_unsigned) {
    static unsigned char empty;
    MYSQL_BIND *parameter = &((MYSQL_BIND *)bind)[index];
    parameter->buffer_type = type;
    parameter->buffer = value ? value : &empty;
    parameter->buffer_length = size;
    parameter->is_unsigned = is_unsigned;
}
void cm_bind_integer(cm_bind_handle bind, cm_argument_handle arguments, unsigned int index,
                                     unsigned long long value, char is_unsigned) {
    union cm_argument *argument = &((union cm_argument *)arguments)[index];
    argument->integer = value;
    cm_bind_parameter(bind, index, MYSQL_TYPE_LONGLONG, &argument->integer, sizeof(argument->integer), is_unsigned);
}
void cm_bind_double(cm_bind_handle bind, cm_argument_handle arguments, unsigned int index, double value) {
    union cm_argument *argument = &((union cm_argument *)arguments)[index];
    argument->floating = value;
    cm_bind_parameter(bind, index, MYSQL_TYPE_DOUBLE, &argument->floating, sizeof(argument->floating), 0);
}
int cm_execute(void *stmt, cm_bind_handle bind) {
    if ((bind && mysql_stmt_bind_param(stmt, bind)) || mysql_stmt_execute(stmt)) return -1;
    return (int)mysql_stmt_field_count(stmt);
}
cm_field_handle cm_result_fields(void *stmt) { return mariadb_stmt_fetch_fields(stmt); }
cm_field_handle cm_column(cm_field_handle fields, unsigned int index) { return &((const MYSQL_FIELD *)fields)[index]; }
const char *cm_column_name(cm_field_handle field) { return ((const MYSQL_FIELD *)field)->name; }
int cm_column_type(cm_field_handle field) { return ((const MYSQL_FIELD *)field)->type; }
unsigned long cm_column_length(cm_field_handle field) { return ((const MYSQL_FIELD *)field)->length; }
unsigned int cm_column_flags(cm_field_handle field) { return ((const MYSQL_FIELD *)field)->flags; }
unsigned int cm_column_charset(cm_field_handle field) { return ((const MYSQL_FIELD *)field)->charsetnr; }

cm_metadata_handle cm_capture_metadata(cm_field_handle fields, unsigned int count) {
    const MYSQL_FIELD *current = fields;
    if (!count || count > SIZE_MAX / sizeof(struct cm_field_metadata)) return NULL;
    size_t size = count * sizeof(struct cm_field_metadata);
    for (unsigned int i = 0; i < count; ++i) {
        if (current[i].name_length > SIZE_MAX - size) return NULL;
        size += current[i].name_length;
    }

    struct cm_field_metadata *snapshot = malloc(size);
    if (!snapshot) return NULL;

    char *name = (char *)(snapshot + count);
    for (unsigned int i = 0; i < count; ++i) {
        const MYSQL_FIELD *field = &current[i];
        unsigned int length = field->name ? field->name_length : 0;
        if (length) memcpy(name, field->name, length);
        snapshot[i] = (struct cm_field_metadata){
            name, length, field->flags, field->charsetnr, field->length, field->type
        };
        name += length;
    }
    return snapshot;
}

int cm_same_metadata(cm_metadata_handle snapshot, cm_field_handle fields, unsigned int count) {
    const struct cm_field_metadata *cached = snapshot;
    const MYSQL_FIELD *current = fields;
    for (unsigned int i = 0; i < count; ++i) {
        const MYSQL_FIELD *field = &current[i];
        const struct cm_field_metadata *entry = &cached[i];
        unsigned int length = field->name ? field->name_length : 0;
        if (entry->type != field->type || entry->length != field->length || entry->flags != field->flags ||
            entry->charset != field->charsetnr || entry->name_length != length ||
            (length && memcmp(entry->name, field->name, length))) return 0;
    }
    return 1;
}

void cm_bind_cell(cm_bind_handle bind, cm_cell_handle cells, unsigned int index, int type, int is_unsigned) {
    MYSQL_BIND *column = &((MYSQL_BIND *)bind)[index];
    struct cm_cell *cell = &((struct cm_cell *)cells)[index];
    cell->length = 0;
    cell->is_null = 0;
    cell->error = 0;
    column->buffer_type = type;
    column->buffer = &cell->value;
    column->buffer_length = sizeof(cell->value.bytes);
    column->is_unsigned = is_unsigned;
    column->length = &cell->length;
    column->is_null = &cell->is_null;
    column->error = &cell->error;
}
int cm_bind_columns(void *stmt, cm_bind_handle bind) { return mysql_stmt_bind_result(stmt, bind); }
int cm_has_bound_columns(void *stmt, cm_const_cell_handle cells) {
    const MYSQL_STMT *statement = stmt;
    const struct cm_cell *first = cells;
    return statement->bind_result_done && statement->bind &&
        statement->bind[0].buffer == &first->value && statement->bind[0].length == &first->length;
}
int cm_fetch(void *stmt) { return mysql_stmt_fetch(stmt); }
void cm_free_rows(void *stmt) { mysql_stmt_free_result(stmt); }
long long cm_cell_info(cm_const_cell_handle cells, unsigned int index) {
    const struct cm_cell *cell = &((const struct cm_cell *)cells)[index];
    if (cell->is_null) return -1;
    if (cell->length > INT_MAX) return -2;
    return ((long long)cell->length << 1) | (cell->error != 0);
}
unsigned long long cm_integer(cm_const_cell_handle cells, unsigned int index) { return ((const struct cm_cell *)cells)[index].value.integer; }
float cm_float(cm_const_cell_handle cells, unsigned int index) { return ((const struct cm_cell *)cells)[index].value.single; }
double cm_double(cm_const_cell_handle cells, unsigned int index) { return ((const struct cm_cell *)cells)[index].value.real; }
int cm_bit(cm_const_cell_handle cells, unsigned int index) {
    const struct cm_cell *cell = &((const struct cm_cell *)cells)[index];
    for (unsigned long i = 0; i < cell->length && i < sizeof(cell->value.bytes); ++i) {
        if (cell->value.bytes[i] != 0) return 1;
    }
    return 0;
}

int cm_copy(void *stmt, cm_const_cell_handle cells, unsigned int index,
                          unsigned char *target, unsigned long size) {
    const struct cm_cell *cell = &((const struct cm_cell *)cells)[index];
    if (size <= sizeof(cell->value.bytes) && !cell->error) {
        memcpy(target, cell->value.bytes, size);
        return 0;
    }
    MYSQL_BIND column = {0};
    column.buffer_type = ((const MYSQL_STMT *)stmt)->bind[index].buffer_type;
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
