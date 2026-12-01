#include <unistd.h>

int rachel_ohos_sdk_probe(void) {
    return (int)getpid();
}
