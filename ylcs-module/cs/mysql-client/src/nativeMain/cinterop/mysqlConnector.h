#ifndef RACHEL_MYSQL_CONNECTOR_H
#define RACHEL_MYSQL_CONNECTOR_H

typedef void *cm_bind_handle;
typedef void *cm_cell_handle;
typedef const void *cm_const_cell_handle;
typedef const void *cm_field_handle;
typedef void *cm_metadata_handle;

int cm_initialize(void);
int cm_thread_begin(void);
void cm_thread_finish(void);
void *cm_init(void);
void cm_close(void *conn);
unsigned int cm_errno(void *conn);
const char *cm_error(void *conn);
const char *cm_state(void *conn);
int cm_command(void *conn, const char *sql, unsigned long bytes);
unsigned int cm_command_columns(void *conn);
unsigned long long cm_command_affected(void *conn);
unsigned long long cm_command_id(void *conn);
int cm_command_more(void *conn);
int cm_configure(void *conn, unsigned int connect_timeout,
                               unsigned int command_timeout, int tls, const char *ca);
int cm_connect(void *conn, const char *host, unsigned int port,
                             const char *user, const char *password, const char *database);
int cm_tls_active(void *conn);
void *cm_statement(void *conn);
int cm_prepare(void *stmt, const char *sql, unsigned long bytes);
unsigned long cm_parameter_count(void *stmt);
cm_bind_handle cm_binds(unsigned int count);
cm_cell_handle cm_cells(unsigned int count);
void cm_free(void *p);
void cm_bind_parameter(cm_bind_handle bind, unsigned int index, int type, void *value,
                                     unsigned long size, char is_unsigned);
int cm_bind_parameters(void *stmt, cm_bind_handle bind);
int cm_execute(void *stmt);
unsigned int cm_columns(void *stmt);
cm_field_handle cm_result_fields(void *stmt);
cm_field_handle cm_column(cm_field_handle fields, unsigned int index);
const char *cm_column_name(cm_field_handle field);
int cm_column_type(cm_field_handle field);
unsigned long cm_column_length(cm_field_handle field);
unsigned int cm_column_flags(cm_field_handle field);
unsigned int cm_column_charset(cm_field_handle field);
cm_metadata_handle cm_capture_metadata(cm_field_handle fields, unsigned int count);
int cm_same_metadata(cm_metadata_handle snapshot, cm_field_handle fields, unsigned int count);
void cm_bind_cell(cm_bind_handle bind, cm_cell_handle cells, unsigned int index, int type, int is_unsigned);
int cm_bind_columns(void *stmt, cm_bind_handle bind);
int cm_has_bound_columns(void *stmt, cm_const_cell_handle cells);
int cm_fetch(void *stmt);
void cm_free_rows(void *stmt);
int cm_null(cm_const_cell_handle cells, unsigned int index);
int cm_cell_error(cm_const_cell_handle cells, unsigned int index);
unsigned long cm_size(cm_const_cell_handle cells, unsigned int index);
unsigned long long cm_integer(cm_const_cell_handle cells, unsigned int index);
float cm_float(cm_const_cell_handle cells, unsigned int index);
double cm_double(cm_const_cell_handle cells, unsigned int index);
int cm_bit(cm_const_cell_handle cells, unsigned int index);
int cm_copy(void *stmt, cm_const_cell_handle cells, unsigned int index,
                          unsigned char *target, unsigned long size);
unsigned long long cm_affected(void *stmt);
unsigned long long cm_insert_id(void *stmt);
int cm_more_results(void *stmt);
unsigned int cm_stmt_errno(void *stmt);
const char *cm_stmt_error(void *stmt);
const char *cm_stmt_state(void *stmt);
void cm_stmt_close(void *stmt);

#endif
