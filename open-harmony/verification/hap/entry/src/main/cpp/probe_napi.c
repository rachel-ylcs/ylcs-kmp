#include <napi/native_api.h>
#include <errno.h>
#include <stdlib.h>

#include "librachel_ohos_probe_api.h"

struct probe_work {
    napi_async_work handle;
    napi_deferred deferred;
    int pid;
    char error[1024];
};

static void execute_probe(napi_env env, void *data) {
    (void)env;
    struct probe_work *work = data;
    work->pid = rachel_ohos_probe(work->error, sizeof(work->error));
}

static void complete_probe(napi_env env, napi_status status, void *data) {
    struct probe_work *work = data;
    napi_value value;
    if (env != NULL) {
        if (status == napi_ok && work->pid > 0 && napi_create_int32(env, work->pid, &value) == napi_ok) {
            napi_resolve_deferred(env, work->deferred, value);
        } else {
            const char *message = work->error[0] == '\0' ? "Kotlin probe did not complete" : work->error;
            napi_value text;
            if (napi_create_string_utf8(env, message, NAPI_AUTO_LENGTH, &text) == napi_ok &&
                napi_create_error(env, NULL, text, &value) == napi_ok) {
                napi_reject_deferred(env, work->deferred, value);
            }
        }
        napi_delete_async_work(env, work->handle);
    }
    free(work);
}

static napi_value kotlin_pid(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value resources;
    if (napi_get_cb_info(env, info, &argc, &resources, NULL, NULL) != napi_ok || argc != 1) {
        napi_throw_type_error(env, NULL, "Expected the Ability ResourceManager");
        return NULL;
    }
    char error[1024] = {0};
    if (!rachel_ohos_initialize_resources(env, resources, error, sizeof(error))) {
        napi_throw_error(env, NULL, error);
        return NULL;
    }
    struct probe_work *work = calloc(1, sizeof(*work));
    if (work == NULL) {
        napi_throw_error(env, NULL, "Could not allocate the Kotlin probe");
        return NULL;
    }
    napi_value name;
    napi_value promise;
    if (napi_create_string_utf8(env, "OpenHarmony Kotlin probe", NAPI_AUTO_LENGTH, &name) != napi_ok ||
        napi_create_promise(env, &work->deferred, &promise) != napi_ok ||
        napi_create_async_work(env, NULL, name, execute_probe, complete_probe, work, &work->handle) != napi_ok ||
        napi_queue_async_work(env, work->handle) != napi_ok) {
        if (work->handle != NULL) napi_delete_async_work(env, work->handle);
        free(work);
        napi_throw_error(env, NULL, "Could not queue the Kotlin probe");
        return NULL;
    }
    return promise;
}

static napi_value render_skiko(napi_env env, napi_callback_info info) {
    size_t argc = 3;
    napi_value argv[3];
    char id[32];
    size_t length;
    int32_t width;
    int32_t height;
    if (napi_get_cb_info(env, info, &argc, argv, NULL, NULL) != napi_ok || argc != 3 ||
        napi_get_value_string_utf8(env, argv[0], id, sizeof(id), &length) != napi_ok || length == 0 ||
        length >= sizeof(id) - 1 || napi_get_value_int32(env, argv[1], &width) != napi_ok ||
        napi_get_value_int32(env, argv[2], &height) != napi_ok) {
        napi_throw_type_error(env, NULL, "Expected XComponent surface ID and pixel dimensions");
        return NULL;
    }
    char *end = NULL;
    errno = 0;
    unsigned long long surface = strtoull(id, &end, 10);
    if (id[0] < '0' || id[0] > '9' || *end != '\0' || errno != 0 || surface == 0) {
        napi_throw_type_error(env, NULL, "Invalid XComponent surface ID");
        return NULL;
    }
    char error[1024] = {0};
    int result = rachel_ohos_draw_skiko(surface, width, height, error, sizeof(error));
    if (result < 0) {
        napi_throw_error(env, NULL, error);
        return NULL;
    }
    napi_value value;
    return napi_create_int32(env, result, &value) == napi_ok ? value : NULL;
}

static napi_value set_compose_foreground(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value value;
    bool foreground;
    if (napi_get_cb_info(env, info, &argc, &value, NULL, NULL) != napi_ok || argc != 1 ||
        napi_get_value_bool(env, value, &foreground) != napi_ok) {
        napi_throw_type_error(env, NULL, "Expected an Ability foreground boolean");
        return NULL;
    }
    if (!rachel_ohos_set_compose_foreground(foreground)) {
        napi_throw_error(env, NULL, "Could not update the OpenHarmony Compose lifecycle");
        return NULL;
    }
    return napi_get_undefined(env, &value) == napi_ok ? value : NULL;
}

static napi_value refresh_compose_theme(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value resources;
    if (napi_get_cb_info(env, info, &argc, &resources, NULL, NULL) != napi_ok || argc != 1) {
        napi_throw_type_error(env, NULL, "Expected the Ability ResourceManager");
        return NULL;
    }
    if (!rachel_ohos_refresh_theme(env, resources)) {
        napi_throw_error(env, NULL, "Could not read the Ability color mode");
        return NULL;
    }
    napi_value result;
    return napi_get_undefined(env, &result) == napi_ok ? result : NULL;
}

static napi_value set_compose_viewport(napi_env env, napi_callback_info info) {
    size_t argc = 3;
    napi_value argv[3];
    int32_t windowId;
    int32_t left;
    int32_t top;
    napi_value result;
    if (napi_get_cb_info(env, info, &argc, argv, NULL, NULL) != napi_ok || argc != 3 ||
        napi_get_value_int32(env, argv[0], &windowId) != napi_ok || windowId < 0 ||
        napi_get_value_int32(env, argv[1], &left) != napi_ok || napi_get_value_int32(env, argv[2], &top) != napi_ok) {
        napi_throw_type_error(env, NULL, "Expected a window ID and window-relative viewport offsets");
        return NULL;
    }
    if (!rachel_ohos_set_compose_viewport(windowId, left, top)) {
        napi_throw_error(env, NULL, "Could not update the OpenHarmony Compose viewport");
        return NULL;
    }
    return napi_get_undefined(env, &result) == napi_ok ? result : NULL;
}

static napi_value dispatch_compose_back(napi_env env, napi_callback_info info) {
    (void)info;
    napi_value result;
    return napi_get_boolean(env, rachel_ohos_dispatch_compose_back(), &result) == napi_ok ? result : NULL;
}

static napi_value request_clipboard_paste(napi_env env, napi_callback_info info) {
    size_t argc = 1;
    napi_value authorization;
    bool granted;
    if (napi_get_cb_info(env, info, &argc, &authorization, NULL, NULL) != napi_ok || argc != 1 ||
        napi_get_value_bool(env, authorization, &granted) != napi_ok) {
        napi_throw_type_error(env, NULL, "Expected the PasteButton authorization result");
        return NULL;
    }
    rachel_ohos_request_clipboard_paste(granted);
    napi_value result;
    return napi_get_undefined(env, &result) == napi_ok ? result : NULL;
}

static napi_value init(napi_env env, napi_value exports) {
    if (!rachel_harmony_initialize_main_dispatcher(env)) {
        napi_throw_error(env, NULL, "Could not initialize the OpenHarmony Kotlin main dispatcher");
        return NULL;
    }
    if (!rachel_ohos_register_compose_probe(env, exports)) {
        napi_throw_error(env, NULL, "Could not register the OpenHarmony Compose surface");
        return NULL;
    }
    napi_property_descriptor properties[] = {
        {.utf8name = "kotlinPid", .method = kotlin_pid, .attributes = napi_default},
        {.utf8name = "setComposeForeground", .method = set_compose_foreground, .attributes = napi_default},
        {.utf8name = "refreshComposeTheme", .method = refresh_compose_theme, .attributes = napi_default},
        {.utf8name = "setComposeViewport", .method = set_compose_viewport, .attributes = napi_default},
        {.utf8name = "dispatchComposeBack", .method = dispatch_compose_back, .attributes = napi_default},
        {.utf8name = "requestClipboardPaste", .method = request_clipboard_paste, .attributes = napi_default},
        {.utf8name = "renderSkiko", .method = render_skiko, .attributes = napi_default}
    };
    if (napi_define_properties(env, exports, sizeof(properties) / sizeof(properties[0]), properties) != napi_ok) {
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
