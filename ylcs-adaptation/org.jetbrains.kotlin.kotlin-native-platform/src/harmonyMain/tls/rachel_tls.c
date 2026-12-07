#include "rachel_tls.h"

#include <pthread.h>
#include <stdlib.h>
#include <string.h>
#include <mbedtls/error.h>
#include <mbedtls/ssl.h>
#include <mbedtls/x509_crt.h>
#include <psa/crypto.h>

typedef struct {
    mbedtls_ssl_context ssl;
    mbedtls_ssl_config config;
    mbedtls_x509_crt trust;
    const uint8_t *input;
    size_t input_size;
    size_t input_used;
    uint8_t *output;
    size_t output_size;
    size_t output_used;
    int last_error;
} rachel_tls;

static pthread_once_t crypto_once = PTHREAD_ONCE_INIT;
static psa_status_t crypto_result;
static pthread_once_t trust_once = PTHREAD_ONCE_INIT;
static mbedtls_x509_crt system_trust;
static int trust_result;

static void init_crypto(void) {
    crypto_result = psa_crypto_init();
}

static void load_system_trust(void) {
    mbedtls_x509_crt_init(&system_trust);
    trust_result = mbedtls_x509_crt_parse_file(&system_trust, "/etc/ssl/certs/cacert.pem");
    if (trust_result != 0) {
        mbedtls_x509_crt_free(&system_trust);
        trust_result = mbedtls_x509_crt_parse_path(&system_trust, "/etc/security/certificates");
    }
    if (trust_result >= 0 && system_trust.raw.p == NULL) trust_result = MBEDTLS_ERR_X509_CERT_VERIFY_FAILED;
}

static int receive_bytes(void *state, unsigned char *destination, size_t length) {
    rachel_tls *session = state;
    size_t available = session->input_size - session->input_used;
    if (available == 0) return MBEDTLS_ERR_SSL_WANT_READ;
    size_t count = length < available ? length : available;
    memcpy(destination, session->input + session->input_used, count);
    session->input_used += count;
    return (int)count;
}

static int send_bytes(void *state, const unsigned char *source, size_t length) {
    rachel_tls *session = state;
    size_t available = session->output_size - session->output_used;
    if (available == 0) return MBEDTLS_ERR_SSL_WANT_WRITE;
    size_t count = length < available ? length : available;
    memcpy(session->output + session->output_used, source, count);
    session->output_used += count;
    return (int)count;
}

void *rachel_tls_create(const char *hostname, const char *trusted_pem, int *error) {
    *error = MBEDTLS_ERR_SSL_BAD_INPUT_DATA;
    if (hostname == NULL || hostname[0] == '\0') return NULL;
    if (pthread_once(&crypto_once, init_crypto) != 0 || crypto_result != PSA_SUCCESS) return NULL;

    rachel_tls *session = calloc(1, sizeof(*session));
    if (session == NULL) {
        *error = MBEDTLS_ERR_SSL_ALLOC_FAILED;
        return NULL;
    }
    mbedtls_ssl_init(&session->ssl);
    mbedtls_ssl_config_init(&session->config);
    mbedtls_x509_crt_init(&session->trust);

    *error = mbedtls_ssl_config_defaults(&session->config, MBEDTLS_SSL_IS_CLIENT,
        MBEDTLS_SSL_TRANSPORT_STREAM, MBEDTLS_SSL_PRESET_DEFAULT);
    if (*error != 0) goto failure;
    mbedtls_ssl_conf_authmode(&session->config, MBEDTLS_SSL_VERIFY_REQUIRED);
    mbedtls_ssl_conf_min_tls_version(&session->config, MBEDTLS_SSL_VERSION_TLS1_2);
#if defined(MBEDTLS_SSL_SESSION_TICKETS) && defined(MBEDTLS_SSL_CLI_C)
    mbedtls_ssl_conf_session_tickets(&session->config, MBEDTLS_SSL_SESSION_TICKETS_DISABLED);
#endif

    if (trusted_pem != NULL) {
        *error = mbedtls_x509_crt_parse(&session->trust, (const unsigned char *)trusted_pem, strlen(trusted_pem) + 1);
        if (*error != 0 || session->trust.raw.p == NULL) {
            if (*error >= 0) *error = MBEDTLS_ERR_X509_INVALID_FORMAT;
            goto failure;
        }
        mbedtls_ssl_conf_ca_chain(&session->config, &session->trust, NULL);
    } else {
        if (pthread_once(&trust_once, load_system_trust) != 0 || trust_result < 0) {
            *error = MBEDTLS_ERR_X509_CERT_VERIFY_FAILED;
            goto failure;
        }
        mbedtls_ssl_conf_ca_chain(&session->config, &system_trust, NULL);
    }

    *error = mbedtls_ssl_setup(&session->ssl, &session->config);
    if (*error != 0) goto failure;
    *error = mbedtls_ssl_set_hostname(&session->ssl, hostname);
    if (*error != 0) goto failure;
    mbedtls_ssl_set_bio(&session->ssl, session, send_bytes, receive_bytes, NULL);
    return session;

failure:
    rachel_tls_destroy(session);
    return NULL;
}

void rachel_tls_destroy(void *handle) {
    rachel_tls *session = handle;
    mbedtls_ssl_free(&session->ssl);
    mbedtls_ssl_config_free(&session->config);
    mbedtls_x509_crt_free(&session->trust);
    free(session);
}

rachel_tls_result rachel_tls_step(void *handle, int operation,
    const uint8_t *input, size_t input_size, uint8_t *output, size_t output_size,
    uint8_t *plaintext, size_t plaintext_size) {
    rachel_tls *session = handle;
    session->input = input;
    session->input_size = input_size;
    session->input_used = 0;
    session->output = output;
    session->output_size = output_size;
    session->output_used = 0;

    int result;
    // An incomplete post-handshake message can be resumed by either a read or a write.
    do {
        switch (operation) {
            case RACHEL_TLS_HANDSHAKE: result = mbedtls_ssl_handshake(&session->ssl); break;
            case RACHEL_TLS_READ: result = mbedtls_ssl_read(&session->ssl, plaintext, plaintext_size); break;
            case RACHEL_TLS_WRITE: result = mbedtls_ssl_write(&session->ssl, plaintext, plaintext_size); break;
            case RACHEL_TLS_CLOSE: result = mbedtls_ssl_close_notify(&session->ssl); break;
            default: result = MBEDTLS_ERR_SSL_BAD_INPUT_DATA; break;
        }
    } while (result == MBEDTLS_ERR_SSL_RECEIVED_NEW_SESSION_TICKET);
    session->last_error = result;
    session->input = NULL;
    session->output = NULL;

    int status = result;
    if (result == MBEDTLS_ERR_SSL_WANT_READ) status = RACHEL_TLS_NEED_INPUT;
    else if (result == MBEDTLS_ERR_SSL_WANT_WRITE) status = RACHEL_TLS_NEED_OUTPUT;
    else if (result == MBEDTLS_ERR_SSL_PEER_CLOSE_NOTIFY || (result == 0 && operation == RACHEL_TLS_READ)) status = RACHEL_TLS_PEER_CLOSED;
    else if (result < 0) status = RACHEL_TLS_FAILURE;
    return (rachel_tls_result){status, session->input_used, session->output_used};
}

uint32_t rachel_tls_verify_flags(const void *handle) {
    const rachel_tls *session = handle;
    return mbedtls_ssl_get_verify_result(&session->ssl);
}

int rachel_tls_last_error(const void *handle) {
    const rachel_tls *session = handle;
    return session->last_error;
}

void rachel_tls_error_message(int error, char *buffer, size_t size) {
    mbedtls_strerror(error, buffer, size);
}
