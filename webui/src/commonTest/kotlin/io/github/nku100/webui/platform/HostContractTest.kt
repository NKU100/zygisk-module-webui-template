package io.github.nku100.webui.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HostContractTest {
    @Test
    fun supportedOnlyWhenEveryRequiredCapabilityAndVersionIsPresent() {
        assertEquals(
            HostSupport.Supported,
            evaluateHostSupport(HostCapabilitySnapshot(true, true, true, 1, 1)),
        )
        assertEquals(
            HostSupport.Unsupported,
            evaluateHostSupport(HostCapabilitySnapshot(false, true, true, 1, 1)),
        )
        assertEquals(
            HostSupport.Unsupported,
            evaluateHostSupport(HostCapabilitySnapshot(true, false, true, 1, 1)),
        )
        assertEquals(
            HostSupport.Unsupported,
            evaluateHostSupport(HostCapabilitySnapshot(true, true, false, 1, 1)),
        )
        assertEquals(
            HostSupport.Unsupported,
            evaluateHostSupport(HostCapabilitySnapshot(true, true, true, 0, 1)),
        )
        assertEquals(
            HostSupport.Unsupported,
            evaluateHostSupport(HostCapabilitySnapshot(true, true, true, 1, 0)),
        )
    }

    @Test
    fun parsesCapabilitySnapshotJsonAndRejectsMalformedValues() {
        val snapshot = parseHostCapabilitySnapshot(
            """{"hasExec":true,"hasToast":true,"hasEnableEdgeToEdge":true,"pmVersion":1,"ioVersion":2}"""
        )

        assertEquals(HostCapabilitySnapshot(true, true, true, 1, 2), snapshot)
        assertFailsWith<IllegalArgumentException> { parseHostCapabilitySnapshot("[]") }
        assertFailsWith<IllegalArgumentException> { parseHostCapabilitySnapshot("{") }
        assertFailsWith<IllegalArgumentException> {
            parseHostCapabilitySnapshot(
                """{"hasExec":true,"hasToast":true,"hasEnableEdgeToEdge":true,"pmVersion":"1","ioVersion":1}"""
            )
        }
    }
}
