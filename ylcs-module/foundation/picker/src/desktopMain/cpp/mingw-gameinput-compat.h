/* SDL 3.5 ships its own GameInput header, which uses the WinRT APP_LOCAL_DEVICE_ID type.
   The Kotlin/Native MinGW sysroot does not ship appmodel.h, so SDL's Windows sources cannot
   parse that header. Declare the type for the Picker MinGW build; gameinput.h only uses pointers to it. */
#ifndef RACHEL_MINGW_GAMEINPUT_COMPAT_H
#define RACHEL_MINGW_GAMEINPUT_COMPAT_H

#ifndef APP_LOCAL_DEVICE_ID
struct APP_LOCAL_DEVICE_ID;
typedef struct APP_LOCAL_DEVICE_ID APP_LOCAL_DEVICE_ID;
#endif

#endif
