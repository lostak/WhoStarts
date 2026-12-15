package com.example.pooltracker

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The privacy policy and the Play Data safety form say the app has no internet
 * permission: everything stays on the phone. This keeps that true for the whole
 * app as built, libraries included (Play's in-app updates talk to the Play Store
 * app, not the internet), by reading the merged manifest Gradle made for this
 * build before the unit tests ran.
 */
class PermissionsTest {

    private val buildDir: File = listOf("build", "app/build")
        .map { File(it) }
        .firstOrNull { File(it, "intermediates").isDirectory }
        ?: error("Run from the project or app directory after a build: can't find build/intermediates")

    private val forbidden = listOf(
        "android.permission.INTERNET",
        "android.permission.ACCESS_NETWORK_STATE",
        "com.google.android.gms.permission.AD_ID",
        "android.permission.READ_EXTERNAL_STORAGE",
        "android.permission.WRITE_EXTERNAL_STORAGE",
        "android.permission.READ_CONTACTS",
        "android.permission.ACCESS_FINE_LOCATION",
        "android.permission.ACCESS_COARSE_LOCATION"
    )

    @Test
    fun theBuiltAppAsksForNoInternetOrPersonalDataPermissions() {
        val manifests = File(buildDir, "intermediates").walkTopDown()
            .filter { it.name == "AndroidManifest.xml" && "merged_manifest" in it.path }
            .toList()
        assertTrue("No merged AndroidManifest.xml under ${buildDir.path}/intermediates", manifests.isNotEmpty())
        for (manifest in manifests) {
            val text = manifest.readText()
            val found = forbidden.filter { "\"$it\"" in text }
            assertTrue("${manifest.path} asks for $found", found.isEmpty())
        }
    }
}
