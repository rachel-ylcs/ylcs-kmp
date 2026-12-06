package org.jetbrains.skia.icu

import org.jetbrains.skia.ExternalSymbolName
import org.jetbrains.skia.impl.InteropPointer
import org.jetbrains.skia.impl.NativePointer

@Suppress("FunctionName")
@ExternalSymbolName("org_jetbrains_skia_icu_LocaleUtils__1nLocaleInfo")
internal external fun _nLocaleInfo(locale: InteropPointer, error: InteropPointer): NativePointer

@Suppress("FunctionName")
@ExternalSymbolName("org_jetbrains_skia_icu_LocaleUtils__1nMapCase")
internal external fun _nMapCase(source: InteropPointer, length: Int, locale: InteropPointer, mode: Int, result: InteropPointer, capacity: Int, error: InteropPointer): Int

@Suppress("FunctionName")
@ExternalSymbolName("org_jetbrains_skia_icu_LocaleUtils__1nIsLowerCase")
internal external fun _nIsLowerCase(codePoint: Int): Boolean
