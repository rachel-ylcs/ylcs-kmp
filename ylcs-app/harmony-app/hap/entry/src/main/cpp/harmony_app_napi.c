#include <napi/native_api.h>
#include "libharmony_app_api.h"

static napi_value init(napi_env env, napi_value exports) {
    return rachel_example_initialize(env, exports) ? exports : NULL;
}

static napi_module example_module = {
    .nm_version = 1,
    .nm_register_func = init,
    .nm_modname = "harmony_app_napi"
};

__attribute__((constructor))
static void register_example(void) {
    napi_module_register(&example_module);
}
