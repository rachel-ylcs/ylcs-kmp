import love.yinlin.repository.openharmony.registerHarmonyGradle

val harmony = rootDir.resolve("open-harmony")
registerHarmonyGradle("assembleHarmonyHap", rootDir, harmony, ":assembleHarmonyApp") {
    group = "build"
    description = "Build the ARM64 HAP"
}
registerHarmonyGradle("verifyHarmonyHap", rootDir, harmony, ":verifyHarmonyApp") {
    group = "verification"
    description = "Install and verify the HAP on the selected OpenHarmony emulator"
}
