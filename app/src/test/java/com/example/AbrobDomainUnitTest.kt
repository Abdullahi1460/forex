package com.example

import com.example.data.network.CbnGithubJsonAdapter
import com.example.data.network.StandardNestedRatesAdapter
import com.example.data.security.KeystoreManager
import com.example.domain.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AbrobDomainUnitTest {

    @Test
    fun orientationHelper_gbp180_normalizesWithoutDoubleFlip() {
        val norm = OrientationHelper.normalize(rotation = 180, flipHorizontal = false, flipVertical = false)
        assertEquals(180, norm.rotation)
        assertTrue(norm.flipHorizontal)
        assertTrue(norm.flipVertical)

        val (flipH, flipV) = OrientationHelper.toParolaFlags(norm)
        assertTrue(flipH)
        assertTrue(flipV)

        val normalFromBothFlips = OrientationHelper.normalize(rotation = 0, flipHorizontal = true, flipVertical = true)
        assertEquals(180, normalFromBothFlips.rotation)
    }

    @Test
    fun zoneValidator_detectsOverlapsAndBounds() {
        val validPrototype = listOf(
            ZoneRange(0, "USD BUY", 0, 3, true),
            ZoneRange(1, "USD SELL", 4, 7, true),
            ZoneRange(2, "GBP BUY", 8, 11, true),
            ZoneRange(3, "GBP SELL", 12, 15, true),
            ZoneRange(4, "EUR BUY", 16, 19, true),
            ZoneRange(5, "EUR SELL", 20, 23, true)
        )
        assertNull(ZoneValidator.validateRanges(validPrototype, 24))

        val overlapping = listOf(
            ZoneRange(0, "USD BUY", 0, 4, true),
            ZoneRange(1, "USD SELL", 4, 7, true)
        )
        assertNotNull(ZoneValidator.validateRanges(overlapping, 24))

        val outOfBounds = listOf(ZoneRange(0, "EUR", 20, 25, true))
        assertNotNull(ZoneValidator.validateRanges(outOfBounds, 24))
    }

    @Test
    fun zoneValidator_rejectsDuplicateAndInputOnlyGpios() {
        assertNull(ZoneValidator.validateGpioPins(23, 18, 5))
        assertNotNull(ZoneValidator.validateGpioPins(23, 23, 5))
        assertNotNull(ZoneValidator.validateGpioPins(34, 18, 5))
    }

    @Test
    fun rateCalculator_spreadAndHybridMarginsWorkAccurately() {
        assertEquals(10.0, RateCalculator.spread(1500.0, 1510.0), 0.001)
        assertEquals(2.0, RateCalculator.percentageSpread(1500.0, 1530.0), 0.001)
        assertEquals(1525.0, RateCalculator.applyMargin(1500.0, AdjustmentType.FIXED, 25.0, 0.5), 0.001)
        assertEquals(1530.0, RateCalculator.applyMargin(1500.0, AdjustmentType.PERCENT, 2.0, 0.5), 0.001)
    }

    @Test
    fun rbacPermissions_enforcesRoleHierarchy() {
        assertFalse(RbacPermissions.canEditRates(UserRole.VIEWER))
        assertTrue(RbacPermissions.canEditRates(UserRole.OPERATOR))
        assertFalse(RbacPermissions.canManageDevices(UserRole.OPERATOR))
        assertTrue(RbacPermissions.canManageDevices(UserRole.ADMIN))
        assertFalse(RbacPermissions.canManageMembers(UserRole.ADMIN))
        assertTrue(RbacPermissions.canManageMembers(UserRole.ORG_OWNER))
        assertFalse(RbacPermissions.canManageFirmware(UserRole.ORG_OWNER))
        assertTrue(RbacPermissions.canManageFirmware(UserRole.SUPER_ADMIN))
    }

    @Test
    fun rateAdapters_parseValidAndSkipMissingPairs() {
        val json = """
            {
              "updated_at": "2026-12-23T12:00:00Z",
              "rates": {
                "USD": { "buy": 1375.0, "sell": 1385.0 },
                "GBP": { "buy": 1830.0, "sell": 1870.0 },
                "EUR": { "buy": 1585.0 }
              }
            }
        """.trimIndent()
        val (quotes, ts) = StandardNestedRatesAdapter().parse(json)
        assertEquals("2026-12-23T12:00:00Z", ts)
        assertEquals(2, quotes.size) // EUR skipped because sell is missing — never fabricated!
        assertEquals("USD", quotes[0].currencyCode)
        assertEquals(1375.0, quotes[0].buyRate, 0.001)
        assertEquals(1385.0, quotes[0].sellRate, 0.001)

        val (cbnQuotes, _) = CbnGithubJsonAdapter().parse("""{"rates":{"USD":{"buy":0,"sell":-5}}}""")
        assertTrue(cbnQuotes.isEmpty())
    }

    @Test
    fun keystoreManager_pbkdf2PasswordHashVerifiesCorrectly() {
        val hash = KeystoreManager.hashPassword("SecureBoard#2026")
        assertTrue(KeystoreManager.verifyPassword("SecureBoard#2026", hash))
        assertFalse(KeystoreManager.verifyPassword("WrongPassword", hash))
    }
}
