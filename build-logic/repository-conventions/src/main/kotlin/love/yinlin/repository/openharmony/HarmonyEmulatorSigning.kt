package love.yinlin.repository.openharmony

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.process.ExecOperations
import java.io.File
import java.time.Instant
import java.util.UUID

object HarmonyEmulatorSigning {
    fun sign(process: ExecOperations, sdkLibraries: File, bundle: String, udid: String, input: File, output: File) {
        val signing = output.parentFile.resolve("signing").apply { mkdirs() }
        val tool = sdkLibraries.resolve("hap-sign-tool.jar")
        val keystore = sdkLibraries.resolve("OpenHarmony.p12").copyTo(signing.resolve("OpenHarmony.p12"), overwrite = true)
        val password = "123456"
        val appAlias = "openharmony application release"
        val caAlias = "openharmony application ca"
        val java = listOf(harmonyJava(), "-jar", tool.absolutePath)
        val certificate = signing.resolve("app-leaf.pem")
        val authorities = listOf("ca", "root ca").map { name ->
            val pem = signing.resolve("$name.pem")
            process.harmonyCommand(listOf(harmonyJava("keytool"), "-exportcert", "-rfc", "-alias", "openharmony application $name",
                "-keystore", keystore.absolutePath, "-storepass", password, "-file", pem.absolutePath), signing)
            pem.readText().trim().replace("\r\n", "\n")
        }
        val dn = "C=CN,O=OpenHarmony,OU=OpenHarmony Team,CN="
        process.harmonyCommand(java + listOf("generate-app-cert", "-keyAlias", appAlias, "-issuerKeyAlias", caAlias,
            "-issuer", dn + "OpenHarmony Application CA", "-subject", dn + "OpenHarmony Application Release",
            "-keystoreFile", keystore.absolutePath, "-keystorePwd", password, "-keyPwd", password, "-issuerKeyPwd", password,
            "-signAlg", "SHA256withECDSA", "-outForm", "cert", "-outFile", certificate.absolutePath, "-validity", "8"), signing)
        val leaf = certificate.readText().trim().replace("\r\n", "\n")
        val chain = signing.resolve("app-cert.pem").apply { writeText((listOf(leaf) + authorities).joinToString("\n", postfix = "\n")) }
        @Suppress("UNCHECKED_CAST")
        val profile = JsonSlurper().parse(sdkLibraries.resolve("UnsgnedDebugProfileTemplate.json")) as MutableMap<String, Any?>
        val now = Instant.now().epochSecond
        profile["uuid"] = UUID.randomUUID().toString()
        profile["validity"] = mapOf("not-before" to now - 300, "not-after" to now + 604800)
        @Suppress("UNCHECKED_CAST")
        val bundleInfo = profile.getValue("bundle-info") as MutableMap<String, Any?>
        bundleInfo["bundle-name"] = bundle
        bundleInfo["development-certificate"] = "$leaf\n"
        @Suppress("UNCHECKED_CAST")
        val debugInfo = profile.getValue("debug-info") as MutableMap<String, Any?>
        debugInfo["device-ids"] = listOf(udid)
        profile["acls"] = mapOf("allowed-acls" to emptyList<String>())
        profile["permissions"] = mapOf("restricted-permissions" to emptyList<String>())
        val unsignedProfile = signing.resolve("debug-profile.json").apply { writeText(JsonOutput.toJson(profile)) }
        val signedProfile = signing.resolve("debug-profile.p7b")
        val options = listOf("-signAlg", "SHA256withECDSA", "-mode", "localSign", "-keystoreFile", keystore.absolutePath,
            "-keyPwd", password, "-keystorePwd", password)
        process.harmonyCommand(java + "sign-profile" + options + listOf("-keyAlias", "openharmony application profile debug",
            "-profileCertFile", sdkLibraries.resolve("OpenHarmonyProfileDebug.pem").absolutePath,
            "-inFile", unsignedProfile.absolutePath, "-outFile", signedProfile.absolutePath), signing)
        process.harmonyCommand(java + "sign-app" + options + listOf("-keyAlias", appAlias, "-appCertFile", chain.absolutePath,
            "-profileFile", signedProfile.absolutePath, "-signCode", "1", "-inFile", input.absolutePath, "-outFile", output.absolutePath), signing)
        process.harmonyCommand(java + listOf("verify-app", "-inFile", output.absolutePath, "-outCertChain", "verified-certs.cer", "-outProfile", "verified-profile.p7b"), signing)
    }
}
