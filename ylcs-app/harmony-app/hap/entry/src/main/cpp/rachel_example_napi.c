#include <napi/native_api.h>
#include "librachel_harmony_example_api.h"

static napi_value set_foreground(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value argument;
    bool foreground;
    if (napi_get_cb_info(env, info, &argc, &argument, NULL, NULL) != napi_ok ||
        argc != 1 || napi_get_value_bool(env, argument, &foreground) != napi_ok) {
        napi_throw_type_error(env, NULL, "Expected a foreground flag");
        return NULL;
    }
    if (!rachel_example_foreground(foreground)) {
        napi_throw_error(env, NULL, "Could not update Compose foreground state");
    }
    return NULL;
}

static napi_value set_viewport(napi_env env, napi_callback_info info) {
    size_t argc = 3;
    napi_value args[3];
    int32_t id, left, top;
    if (napi_get_cb_info(env, info, &argc, args, NULL, NULL) != napi_ok || argc != 3 ||
        napi_get_value_int32(env, args[0], &id) != napi_ok || id < 0 ||
        napi_get_value_int32(env, args[1], &left) != napi_ok ||
        napi_get_value_int32(env, args[2], &top) != napi_ok) {
        napi_throw_type_error(env, NULL, "Expected a window ID and viewport offsets");
        return NULL;
    }
    if (!rachel_example_viewport(id, left, top)) {
        napi_throw_error(env, NULL, "Could not update the Compose viewport");
    }
    return NULL;
}

static napi_value dispatch_back(napi_env env, napi_callback_info info) {
    (void)info;
    napi_value result;
    return napi_get_boolean(env, rachel_example_back(), &result) == napi_ok ? result : NULL;
}

static napi_value init(napi_env env, napi_value exports) {
    if (!rachel_example_initialize(env, exports)) {
        napi_throw_error(env, NULL, "Could not initialize the Kotlin/Native Compose example");
        return NULL;
    }
    napi_property_descriptor properties[] = {
        {.utf8name = "setForeground", .method = set_foreground, .attributes = napi_default},
        {.utf8name = "setViewport", .method = set_viewport, .attributes = napi_default},
        {.utf8name = "dispatchBack", .method = dispatch_back, .attributes = napi_default}
    };
    return napi_define_properties(env, exports, sizeof(properties) / sizeof(properties[0]), properties) == napi_ok ? exports : NULL;
}

static napi_module example_module = {
    .nm_version = 1,
    .nm_register_func = init,
    .nm_modname = "rachel_example_napi"
};

__attribute__((constructor))
static void register_example(void) {
    napi_module_register(&example_module);
}
