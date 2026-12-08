#define SDL_MAIN_HANDLED
#include "rachel_picker.h"
#include <SDL3/SDL.h>
#include <SDL3/SDL_main.h>

#ifdef SDL_PLATFORM_MACOS
#import <Cocoa/Cocoa.h>
#endif

typedef struct {
    RachelPickerCallback callback;
    void *userdata;
    SDL_AtomicInt finished;
} RachelPickerDialog;

static void SDLCALL complete_dialog(void *userdata, const char *const *files, int filter) {
    RachelPickerDialog *dialog = userdata;
    dialog->callback(dialog->userdata, files, filter);
    SDL_SetAtomicInt(&dialog->finished, 1);
}

static bool show_dialog(RachelPickerCallback callback, void *userdata, const char *pattern, const char *filename, bool many) {
    static bool initialized = false;
    if (!initialized) {
        SDL_SetMainReady();
        if (!SDL_Init(SDL_INIT_EVENTS)) return false;
        initialized = true;
    }

    SDL_PropertiesID properties = SDL_CreateProperties();
    if (!properties) return false;

    SDL_DialogFileFilter filter = { "Files", pattern };
    bool configured = SDL_SetPointerProperty(properties, SDL_PROP_FILE_DIALOG_FILTERS_POINTER, &filter) &&
        SDL_SetNumberProperty(properties, SDL_PROP_FILE_DIALOG_NFILTERS_NUMBER, 1) &&
        SDL_SetBooleanProperty(properties, SDL_PROP_FILE_DIALOG_MANY_BOOLEAN, many) &&
        (!filename || SDL_SetStringProperty(properties, SDL_PROP_FILE_DIALOG_LOCATION_STRING, filename));
    if (!configured) {
        SDL_DestroyProperties(properties);
        return false;
    }

    RachelPickerDialog dialog = { .callback = callback, .userdata = userdata };
    SDL_FileDialogType type = filename ? SDL_FILEDIALOG_SAVEFILE : SDL_FILEDIALOG_OPENFILE;
    SDL_ShowFileDialogWithProperties(type, complete_dialog, &dialog, properties);
    while (!SDL_GetAtomicInt(&dialog.finished)) {
        SDL_PumpEvents();
        SDL_Delay(10);
    }
    SDL_DestroyProperties(properties);
    return true;
}

bool rachel_picker_show_dialog(RachelPickerCallback callback, void *userdata, const char *pattern, const char *filename, bool many) {
#ifdef SDL_PLATFORM_MACOS
    @autoreleasepool {
        [NSApplication sharedApplication];
        return show_dialog(callback, userdata, pattern, filename, many);
    }
#else
    return show_dialog(callback, userdata, pattern, filename, many);
#endif
}

const char *rachel_picker_error(void) {
    return SDL_GetError();
}
