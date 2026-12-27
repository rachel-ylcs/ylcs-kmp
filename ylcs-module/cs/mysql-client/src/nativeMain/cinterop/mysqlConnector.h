#ifndef RACHEL_MYSQL_CONNECTOR_H
#define RACHEL_MYSQL_CONNECTOR_H

typedef struct st_mysql_bind cm_bind;
typedef struct st_mysql_field cm_field;
typedef struct cm_cell cm_cell;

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
cm_bind *cm_binds(unsigned int count);
cm_cell *cm_cells(unsigned int count);
void cm_free(void *p);
void cm_bind_parameter(cm_bind *bind, unsigned int index, int type, void *value,
                                     unsigned long size, char is_unsigned);
int cm_bind_parameters(void *stmt, cm_bind *bind);
int cm_execute(void *stmt);
unsigned int cm_columns(void *stmt);
const cm_field *cm_result_fields(void *stmt);
const cm_field *cm_column(const cm_field *fields, unsigned int index);
const char *cm_column_name(const cm_field *field);
int cm_column_type(const cm_field *field);
unsigned long cm_column_length(const cm_field *field);
unsigned int cm_column_flags(const cm_field *field);
unsigned int cm_column_charset(const cm_field *field);
void cm_bind_cell(cm_bind *bind, cm_cell *cells, unsigned int index, int type, int is_unsigned);
int cm_bind_columns(void *stmt, cm_bind *bind);
int cm_fetch(void *stmt);
void cm_free_rows(void *stmt);
int cm_null(const cm_cell *cells, unsigned int index);
int cm_cell_error(const cm_cell *cells, unsigned int index);
unsigned long cm_size(const cm_cell *cells, unsigned int index);
unsigned long long cm_integer(const cm_cell *cells, unsigned int index);
float cm_float(const cm_cell *cells, unsigned int index);
double cm_double(const cm_cell *cells, unsigned int index);
int cm_bit(const cm_cell *cells, unsigned int index);
int cm_copy(void *stmt, const cm_bind *bind, const cm_cell *cells, unsigned int index,
                          unsigned char *target, unsigned long size);
unsigned long long cm_affected(void *stmt);
unsigned long long cm_insert_id(void *stmt);
int cm_more_results(void *stmt);
unsigned int cm_stmt_errno(void *stmt);
const char *cm_stmt_error(void *stmt);
const char *cm_stmt_state(void *stmt);
void cm_stmt_close(void *stmt);

#endif
