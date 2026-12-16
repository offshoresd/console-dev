package com.console.framework.core.manifest

import com.console.framework.api.InstallRejection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleManifestValidatorTest {

    private fun json(
        id: String = "demo",
        name: String = "示例",
        version: String = "1.2.3",
        capabilities: String = """["time.system"]""",
        permissions: String = """["android.permission.POST_NOTIFICATIONS"]""",
        imports: String = "[]",
        unmanaged: Boolean = false,
        minFw: String = "1.0.0",
    ): String = """{"id":"$id","name":"$name","version":"$version","packageName":"com.console.module.$id","entry":"com.console.module.demo.DemoModule","runtime":"external_apk","hidden":false,"capabilities":$capabilities,"permissions":$permissions,"ipc":{"exports":["query"],"imports":$imports},"minFrameworkVersion":"$minFw","unmanagedNetwork":$unmanaged}"""

    private val ctxDeclared = ValidationContext(
        declaredPermissions = setOf("android.permission.POST_NOTIFICATIONS")
    )

    @Test fun valid_manifest_passes() {
        val r = ModuleManifestValidator.parse(json(), ctxDeclared)
        assertTrue(r is ManifestValidation.Valid)
    }

    @Test fun invalid_json_rejected() {
        val r = ModuleManifestValidator.parse("{not json", ctxDeclared)
        assertEquals(ManifestValidation.Invalid(InstallRejection.INVALID_MANIFEST, "JSON 解析失败"), r)
    }

    @Test fun invalid_id_rejected() {
        val r = ModuleManifestValidator.parse(json(id = "Bad"), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.INVALID_MANIFEST)
    }

    @Test fun invalid_semver_rejected() {
        val r = ModuleManifestValidator.parse(json(version = "1.2"), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.INVALID_MANIFEST)
    }

    @Test fun unknown_capability_rejected() {
        val r = ModuleManifestValidator.parse(json(capabilities = """["time.system","no.such"]"""), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.INVALID_CAPABILITY)
    }

    @Test fun reserved_capability_rejected() {
        val r = ModuleManifestValidator.parse(json(capabilities = """["framework.manage"]"""), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.INVALID_CAPABILITY)
    }

    @Test fun duplicate_rejected() {
        val r = ModuleManifestValidator.parse(json(), ctxDeclared.copy(existingIds = setOf("demo")))
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.DUPLICATE)
    }

    @Test fun undeclared_permission_rejected() {
        val r = ModuleManifestValidator.parse(json(), ValidationContext(declaredPermissions = emptySet()))
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.PERMISSION_MISMATCH)
    }

    @Test fun missing_dependency_rejected() {
        val r = ModuleManifestValidator.parse(json(imports = """["other"]"""), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.MISSING_DEPENDENCY)
    }

    @Test fun unmanaged_network_without_internet_inconsistent() {
        val r = ModuleManifestValidator.parse(json(unmanaged = true), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.INCONSISTENT)
    }

    @Test fun framework_version_too_old_rejected() {
        val r = ModuleManifestValidator.parse(json(minFw = "2.0.0"), ctxDeclared)
        assertTrue(r is ManifestValidation.Invalid && r.rejection == InstallRejection.FRAMEWORK_TOO_OLD)
    }

    @Test fun compare_version_ordering() {
        assertEquals(0, ModuleManifestValidator.compareVersion("1.2.3", "1.2.3"))
        assertTrue(ModuleManifestValidator.compareVersion("1.10.0", "1.9.9") > 0)
        assertTrue(ModuleManifestValidator.compareVersion("1.0.0", "1.0.1") < 0)
    }
}
