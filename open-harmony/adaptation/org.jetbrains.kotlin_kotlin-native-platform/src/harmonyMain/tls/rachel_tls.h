#ifndef RACHEL_HARMONY_TLS_H
#define RACHEL_HARMONY_TLS_H

#include <stddef.h>
#include <stdint.h>

typedef struct rachel_tls rachel_tls;

#define RACHEL_TLS_HANDSHAKE 0
#define RACHEL_TLS_READ 1
#define RACHEL_TLS_WRITE 2
#define RACHEL_TLS_CLOSE 3
#define RACHEL_TLS_NEED_INPUT (-1)
#define RACHEL_TLS_NEED_OUTPUT (-2)
#define RACHEL_TLS_PEER_CLOSED (-3)
#define RACHEL_TLS_FAILURE (-4)

typedef struct {
    int status;
    size_t input_used;
    size_t output_used;
} rachel_tls_result;

rachel_tls *rachel_tls_create(const char *hostname, const char *trusted_pem, int *error);
void rachel_tls_destroy(rachel_tls *session);
rachel_tls_result rachel_tls_step(rachel_tls *session, int operation,
    const uint8_t *input, size_t input_size, uint8_t *output, size_t output_size,
    uint8_t *plaintext, size_t plaintext_size);
uint32_t rachel_tls_verify_flags(const rachel_tls *session);
int rachel_tls_last_error(const rachel_tls *session);
void rachel_tls_error_message(int error, char *buffer, size_t size);

#endif
