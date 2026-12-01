#include <napi/native_api.h>

#include "librachel_ohos_probe_api.h"

static napi_value kotlin_pid(napi_env env, napi_callback_info info) {
    (void)info;
    char error[1024] = {0};
    const int pid = rachel_ohos_probe(error, sizeof(error));
    if (pid < 0) {
        napi_throw_error(env, NULL, error);
        return NULL;
    }
    napi_value result;
    if (napi_create_int32(env, pid, &result) != napi_ok) {
        return NULL;
    }
    return result;
}

static napi_value init(napi_env env, napi_value exports) {
    napi_property_descriptor property = {
        .utf8name = "kotlinPid",
        .method = kotlin_pid,
        .attributes = napi_default
    };
    if (napi_define_properties(env, exports, 1, &property) != napi_ok) {
        return NULL;
    }
    return exports;
}

static napi_module probe_module = {
    .nm_version = 1,
    .nm_register_func = init,
    .nm_modname = "rachel_probe_napi"
};

__attribute__((constructor))
static void register_probe(void) {
    napi_module_register(&probe_module);
}
