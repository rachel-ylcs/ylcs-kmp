#ifndef RACHEL_PICKER_H
#define RACHEL_PICKER_H

#include <stdbool.h>

typedef void (*RachelPickerCallback)(void *userdata, const char *const *files, int filter);

/* Shows the dialog on the Picker thread and returns after its callback, or false if setup fails. */
bool rachel_picker_show_dialog(RachelPickerCallback callback, void *userdata, const char *pattern, const char *filename, bool many);
const char *rachel_picker_error(void);

#endif
