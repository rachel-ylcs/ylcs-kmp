@file:OptIn(ExperimentalForeignApi::class)
package love.yinlin.platform.harmony.core

import kotlinx.cinterop.*
import platform.harmony.ui.*

object HarmonyHiTrace {
    enum class Level {
        Debug, Info, Critical, Commercial;

        internal val native: HiTrace_Output_Level get() = when (this) {
            Debug -> HITRACE_LEVEL_DEBUG
            Info -> HITRACE_LEVEL_INFO
            Critical -> HITRACE_LEVEL_CRITICAL
            Commercial -> HITRACE_LEVEL_COMMERCIAL
        }
    }

    enum class Flag(val native: HiTrace_Flag) {
        IncludeAsync(HITRACE_FLAG_INCLUDE_ASYNC),
        DoNotCreateSpan(HITRACE_FLAG_DONOT_CREATE_SPAN),
        TracepointInfo(HITRACE_FLAG_TP_INFO),
        NoBeInfo(HITRACE_FLAG_NO_BE_INFO),
        DoNotEnableLog(HITRACE_FLAG_DONOT_ENABLE_LOG),
        FaultTrigger(HITRACE_FLAG_FAULT_TRIGGER),
        DeviceToDeviceTracepointInfo(HITRACE_FLAG_D2D_TP_INFO),
    }

    enum class CommunicationMode {
        Default, Thread, Process, Device;

        internal val native: HiTrace_Communication_Mode get() = when (this) {
            Default -> HITRACE_CM_DEFAULT
            Thread -> HITRACE_CM_THREAD
            Process -> HITRACE_CM_PROCESS
            Device -> HITRACE_CM_DEVICE
        }
    }

    enum class TracepointType {
        ClientSend, ClientReceive, ServerSend, ServerReceive, General;

        internal val native: HiTrace_Tracepoint_Type get() = when (this) {
            ClientSend -> HITRACE_TP_CS
            ClientReceive -> HITRACE_TP_CR
            ServerSend -> HITRACE_TP_SS
            ServerReceive -> HITRACE_TP_SR
            General -> HITRACE_TP_GENERAL
        }
    }

    fun flagsOf(vararg flags: Flag): Int = flags.fold(0) { total, flag -> total or flag.native.toInt() }

    fun startTrace(name: String) = OH_HiTrace_StartTrace(name)

    fun finishTrace() = OH_HiTrace_FinishTrace()

    fun startAsyncTrace(name: String, taskId: Int) = OH_HiTrace_StartAsyncTrace(name, taskId)

    fun finishAsyncTrace(name: String, taskId: Int) = OH_HiTrace_FinishAsyncTrace(name, taskId)

    fun countTrace(name: String, count: Long) = OH_HiTrace_CountTrace(name, count)

    fun startTraceEx(level: Level, name: String, customArgs: String) = OH_HiTrace_StartTraceEx(level.native, name, customArgs)

    fun finishTraceEx(level: Level) = OH_HiTrace_FinishTraceEx(level.native)

    fun startAsyncTraceEx(level: Level, name: String, taskId: Int, customCategory: String, customArgs: String) = OH_HiTrace_StartAsyncTraceEx(level.native, name, taskId, customCategory, customArgs)

    fun finishAsyncTraceEx(level: Level, name: String, taskId: Int) = OH_HiTrace_FinishAsyncTraceEx(level.native, name, taskId)

    fun countTraceEx(level: Level, name: String, count: Long) = OH_HiTrace_CountTraceEx(level.native, name, count)

    fun isTraceEnabled(): Boolean = OH_HiTrace_IsTraceEnabled()

    fun endChain() = OH_HiTrace_EndChain()

    fun setId(id: HarmonyHiTraceId) = id.useNative { OH_HiTrace_SetId(it) }

    fun clearId() = OH_HiTrace_ClearId()

    fun tracepoint(mode: CommunicationMode, type: TracepointType, id: HarmonyHiTraceId?, format: String) {
        if (id == null) OH_HiTrace_Tracepoint(mode.native, type.native, null, format)
        else id.useNative { OH_HiTrace_Tracepoint(mode.native, type.native, it, format) }
    }

    fun tracepoint(mode: CommunicationMode, type: TracepointType, id: HarmonyHiTraceId?, format: String, value: String) {
        if (id == null) OH_HiTrace_Tracepoint(mode.native, type.native, null, format, value)
        else id.useNative { OH_HiTrace_Tracepoint(mode.native, type.native, it, format, value) }
    }

    fun tracepoint(mode: CommunicationMode, type: TracepointType, id: HarmonyHiTraceId?, format: String, value: Long) {
        if (id == null) OH_HiTrace_Tracepoint(mode.native, type.native, null, format, value)
        else id.useNative { OH_HiTrace_Tracepoint(mode.native, type.native, it, format, value) }
    }

    fun initId(): HarmonyHiTraceId = memScoped {
        val id = alloc<HiTraceId>()
        OH_HiTrace_InitId(id.ptr)
        id.snapshot()
    }

    fun idFromBytes(bytes: ByteArray): HarmonyHiTraceId = memScoped {
        val id = alloc<HiTraceId>()
        val data = allocArray<UByteVar>(maxOf(bytes.size, 1))
        bytes.forEachIndexed { index, byte -> data[index] = byte.toUByte() }
        OH_HiTrace_IdFromBytes(id.ptr, data, bytes.size)
        id.snapshot()
    }

    fun idToBytes(id: HarmonyHiTraceId): ByteArray = id.useNative { native -> memScoped {
        val capacity = 32
        val data = allocArray<UByteVar>(capacity)
        val length = OH_HiTrace_IdToBytes(native, data, capacity)
        check(length in 0 .. capacity) { "OpenHarmony IdToBytes returned an invalid length: $length" }
        ByteArray(length) { data[it].toByte() }
    } }

    fun isIdValid(id: HarmonyHiTraceId): Boolean = id.useNative { OH_HiTrace_IsIdValid(it) }

    fun isFlagEnabled(id: HarmonyHiTraceId, flag: Flag): Boolean = id.useNative { OH_HiTrace_IsFlagEnabled(it, flag.native) }

    fun enableFlag(id: HarmonyHiTraceId, flag: Flag): HarmonyHiTraceId = id.useNative { native ->
        OH_HiTrace_EnableFlag(native, flag.native)
        native.pointed.snapshot()
    }

    fun getFlags(id: HarmonyHiTraceId): Int = id.useNative { OH_HiTrace_GetFlags(it) }

    fun setFlags(id: HarmonyHiTraceId, flags: Int): HarmonyHiTraceId = id.useNative { native ->
        OH_HiTrace_SetFlags(native, flags)
        native.pointed.snapshot()
    }

    fun getChainId(id: HarmonyHiTraceId): ULong = id.useNative { OH_HiTrace_GetChainId(it) }

    fun setChainId(id: HarmonyHiTraceId, chainId: ULong): HarmonyHiTraceId = id.useNative { native ->
        OH_HiTrace_SetChainId(native, chainId)
        native.pointed.snapshot()
    }

    fun getSpanId(id: HarmonyHiTraceId): ULong = id.useNative { OH_HiTrace_GetSpanId(it) }

    fun setSpanId(id: HarmonyHiTraceId, spanId: ULong): HarmonyHiTraceId = id.useNative { native ->
        OH_HiTrace_SetSpanId(native, spanId)
        native.pointed.snapshot()
    }

    fun getParentSpanId(id: HarmonyHiTraceId): ULong = id.useNative { OH_HiTrace_GetParentSpanId(it) }

    fun setParentSpanId(id: HarmonyHiTraceId, parentSpanId: ULong): HarmonyHiTraceId = id.useNative { native ->
        OH_HiTrace_SetParentSpanId(native, parentSpanId)
        native.pointed.snapshot()
    }

    fun registerTraceListener(listener: (Boolean) -> Unit): Int {
        check(owner == null) { "A HiTrace trace listener is already registered" }
        owner = listener
        val index = OH_HiTrace_RegisterTraceListener(traceListener)
        if (index < 0) owner = null
        return index
    }

    fun unregisterTraceListener(index: Int): Int {
        val status = OH_HiTrace_UnregisterTraceListener(index)
        if (status == 0) owner = null
        return status
    }

    private var owner: ((Boolean) -> Unit)? = null

    private val traceListener = staticCFunction { enabled: Boolean ->
        val receiver = owner
        if (receiver != null) receiver(enabled)
    }
}

private fun HiTraceId.snapshot() = HarmonyHiTraceId(chainId, spanId, parentSpanId, flags.toInt(), valid != 0UL)
