package com.example.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteConfigValidatorTest {

    @Test
    fun `valid json with unknown future keys parses and applies version override`() {
        val rawJson = """
            {
              "schemaVersion": 1,
              "configVersion": 14,
              "publishedAt": "2026-12-15T10:00:00Z",
              "ttlSeconds": 600,
              "futureExperimentalBlock": { "enabled": true },
              "compatibility": {
                "minAppVersionCode": 1,
                "minSupportedSchemaVersion": 1
              },
              "theme": {
                "useServerThemeColors": true,
                "primaryColorHex": "#10B981",
                "secondaryColorHex": "#38BDF8",
                "tertiaryColorHex": "#2DD4BF",
                "darkBackgroundTopHex": "#0A0D16",
                "darkBackgroundBottomHex": "#06080D",
                "lightBackgroundTopHex": "#F4F7FC",
                "lightBackgroundBottomHex": "#E7EDF8",
                "ambientGlowPrimaryHex": "#3810B981",
                "ambientGlowSecondaryHex": "#2838BDF8",
                "cardCornerRadiusDp": 20.0,
                "glassSurfaceAlphaScale": 1.0
              },
              "versionOverrides": [
                {
                  "minVersionCode": 1,
                  "maxVersionCode": 2,
                  "description": "Legacy v1-v2 override",
                  "parameters": {
                    "feedPageSize": 18,
                    "configRefreshIntervalMinutes": 10,
                    "networkTimeoutSeconds": 10,
                    "enableDataSaverMode": true,
                    "maxConcurrentDownloads": 1
                  }
                }
              ]
            }
        """.trimIndent()

        val result = RemoteConfigValidator.parseAndValidate(rawJson, appVersionCode = 1)
        assertTrue(result is RemoteValidationResult.Valid)
        val valid = result as RemoteValidationResult.Valid
        assertEquals(14L, valid.resolvedPayload.configVersion)
        assertEquals("#10B981", valid.resolvedPayload.theme.primaryColorHex)
        assertEquals(18, valid.resolvedPayload.parameters.feedPageSize)
        assertTrue(valid.resolvedPayload.parameters.enableDataSaverMode)
        assertEquals("Legacy v1-v2 override", valid.appliedRuleDescription)
    }

    @Test
    fun `incomplete or malformed json is rejected`() {
        val missingRequired = """{"theme": {"primaryColorHex": "#FF2D55"}}"""
        val res1 = RemoteConfigValidator.parseAndValidate(missingRequired, appVersionCode = 1)
        assertTrue(res1 is RemoteValidationResult.Invalid)

        val brokenSyntax = """{ "schemaVersion": 1, "configVersion": """
        val res2 = RemoteConfigValidator.parseAndValidate(brokenSyntax, appVersionCode = 1)
        assertTrue(res2 is RemoteValidationResult.Invalid)
    }

    @Test
    fun `invalid hex color and out of bounds numeric parameters are rejected`() {
        val badPayload = RemoteConfigPayload(
            configVersion = 2L,
            theme = RemoteThemeConfig(primaryColorHex = "not-a-color"),
            parameters = RemoteFunctionalParameters(feedPageSize = 999)
        )
        val result = RemoteConfigValidator.validatePayload(badPayload, appVersionCode = 1)
        assertTrue(result is RemoteValidationResult.Invalid)
        val invalid = result as RemoteValidationResult.Invalid
        assertTrue(invalid.reasons.any { it.contains("primaryColorHex") })
        assertTrue(invalid.reasons.any { it.contains("feedPageSize") })
    }

    @Test
    fun `non-https url is rejected in apkUpdate and action targets`() {
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("http://example.com/config.json"))
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("https://localhost/config.json"))
        assertFalse(RemoteConfigValidator.isValidHttpsUrl("file:///sdcard/config.json"))
        assertTrue(RemoteConfigValidator.isValidHttpsUrl("https://cdn.example.com/youtube-go/config.json"))

        val payload = RemoteConfigPayload(
            apkUpdate = RemoteApkUpdateConfig(
                latestVersionCode = 2,
                officialUpdateUrl = "http://insecure.example.com/app.apk"
            )
        )
        val result = RemoteConfigValidator.validatePayload(payload, appVersionCode = 1)
        assertTrue(result is RemoteValidationResult.Invalid)
    }

    @Test
    fun `incompatible schema or app version is marked incompatible`() {
        val payload = RemoteConfigPayload(
            compatibility = RemoteCompatibilityConfig(
                minAppVersionCode = 5,
                minSupportedSchemaVersion = 99
            )
        )
        val result = RemoteConfigValidator.validatePayload(payload, appVersionCode = 1)
        assertTrue(result is RemoteValidationResult.Invalid)
        assertTrue((result as RemoteValidationResult.Invalid).isVersionIncompatible)
    }

    @Test
    fun `sha256 pin verification accepts matching hash and rejects mismatch`() {
        val raw = """{"schemaVersion":1,"configVersion":5}"""
        val sha = RemoteConfigValidator.computeSha256Hex(raw.toByteArray(Charsets.UTF_8))

        val ok = RemoteConfigValidator.parseAndValidate(
            rawJson = raw,
            appVersionCode = 1,
            expectedSha256Pin = sha
        )
        assertTrue(ok is RemoteValidationResult.Valid)

        val bad = RemoteConfigValidator.parseAndValidate(
            rawJson = raw,
            appVersionCode = 1,
            expectedSha256Pin = "0".repeat(64)
        )
        assertTrue(bad is RemoteValidationResult.Invalid)
    }
}
