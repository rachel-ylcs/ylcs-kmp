#include "FontMgrDefaultFactory.hh"
#include "ports/SkFontMgr_directory.h"

sk_sp<SkFontMgr> SkFontMgrSkikoDefault() {
    return SkFontMgr_New_Custom_Directory("/system/fonts");
}
