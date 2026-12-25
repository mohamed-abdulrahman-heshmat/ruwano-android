package com.ruwano.launcher.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What one run of the filter learned is not told about the next one. */
class VpnStatusTest {
    @After fun tearDown() = VpnStatus.stopped()

    @Test fun aLookupThatEndsAfterTheStopChangesNothing() {
        VpnStatus.started()
        VpnStatus.resolver(false)
        assertEquals(false, VpnStatus.resolverReachable.value)
        VpnStatus.stopped()
        VpnStatus.resolver(false)
        assertNull(VpnStatus.resolverReachable.value)
        VpnStatus.started(hasApps = false)
        assertNull(VpnStatus.resolverReachable.value)
        assertEquals(false, VpnStatus.hasApps.value)
        VpnStatus.appsChanged(true)
        assertEquals(true, VpnStatus.hasApps.value)
    }
}
