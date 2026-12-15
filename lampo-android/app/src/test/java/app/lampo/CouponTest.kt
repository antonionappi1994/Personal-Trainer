package app.lampo

import androidx.test.core.app.ApplicationProvider
import app.lampo.billing.ProManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CouponTest {
    @Test
    fun validCodes() {
        assertTrue(ProManager.isValidCoupon("hyperversum"))
        assertTrue(ProManager.isValidCoupon("  HyperVersum "))
        assertTrue(ProManager.isValidCoupon("HYPERVERSUM\n"))
        assertFalse(ProManager.isValidCoupon("hyperversu"))
        assertFalse(ProManager.isValidCoupon("hyperversum1"))
        assertFalse(ProManager.isValidCoupon(""))
        assertFalse(ProManager.isValidCoupon("   "))
    }

    @Test
    fun redeemUnlocksProAndPersists() {
        val app = ApplicationProvider.getApplicationContext<LampoApplication>()
        val scope = CoroutineScope(Dispatchers.Unconfined)
        val first = ProManager(app, scope)
        assertFalse(first.isPro.value)
        assertFalse(first.redeemCoupon("sbagliato"))
        assertFalse(first.isPro.value)
        assertTrue(first.redeemCoupon("Hyperversum"))
        assertTrue(first.isPro.value)
        // Al riavvio dell'app resta Pro.
        assertTrue(ProManager(app, scope).isPro.value)
        // Il coupon non si perde se si spegne l'interruttore di debug.
        first.setProForTesting(false)
        assertTrue(first.isPro.value)
    }
}
