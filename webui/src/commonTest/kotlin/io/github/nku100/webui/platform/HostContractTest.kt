package io.github.nku100.webui.platform

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class HostContractTest {
    private val kernelSu = HostCapabilitySnapshot(
        hasExec = true,
        hasToast = true,
        hasEnableEdgeToEdge = true,
        hasEnableInsets = false,
        pmVersion = 1,
        ioVersion = 1,
    )

    @Test
    fun supportsInsetsStylesheetWithoutEnableEdgeToEdge() {
        val snapshot = parseHostCapabilitySnapshot(
            """{"hasExec":true,"hasToast":true,"hasEnableEdgeToEdge":false,"hasEnableInsets":true,"pmVersion":1,"ioVersion":1}"""
        )

        assertEquals(kernelSu.copy(hasEnableEdgeToEdge = false, hasEnableInsets = true), snapshot)
        assertEquals(HostSupport.Supported, evaluateHostSupport(snapshot))
    }

    @Test
    fun supportedOnlyWhenEveryRequiredCapabilityAndVersionIsPresent() {
        assertEquals(HostSupport.Unsupported, evaluateHostSupport(kernelSu.copy(hasEnableEdgeToEdge = false)))
        val apatch = kernelSu.copy(hasEnableEdgeToEdge = false, hasEnableInsets = true)
        for (host in listOf(kernelSu, apatch, kernelSu.copy(hasEnableInsets = true))) {
            assertEquals(HostSupport.Supported, evaluateHostSupport(host))
            assertEquals(HostSupport.Unsupported, evaluateHostSupport(host.copy(hasExec = false)))
            assertEquals(HostSupport.Unsupported, evaluateHostSupport(host.copy(hasToast = false)))
            assertEquals(HostSupport.Unsupported, evaluateHostSupport(host.copy(pmVersion = 0)))
            assertEquals(HostSupport.Unsupported, evaluateHostSupport(host.copy(ioVersion = 0)))
        }
    }

    @Test
    fun parsesCapabilitySnapshotJsonAndRejectsMalformedValues() {
        val snapshot = parseHostCapabilitySnapshot(
            """{"hasExec":true,"hasToast":true,"hasEnableEdgeToEdge":true,"hasEnableInsets":false,"pmVersion":1,"ioVersion":2}"""
        )

        assertEquals(kernelSu.copy(ioVersion = 2), snapshot)
        assertFailsWith<IllegalArgumentException> { parseHostCapabilitySnapshot("[]") }
        assertFailsWith<IllegalArgumentException> { parseHostCapabilitySnapshot("{") }
        assertFailsWith<IllegalArgumentException> {
            parseHostCapabilitySnapshot(
                """{"hasExec":true,"hasToast":true,"hasEnableEdgeToEdge":true,"hasEnableInsets":false,"pmVersion":"1","ioVersion":1}"""
            )
        }
        assertFailsWith<IllegalArgumentException> {
            parseHostCapabilitySnapshot(
                """{"hasExec":true,"hasToast":true,"hasEnableEdgeToEdge":false,"hasEnableInsets":"true","pmVersion":1,"ioVersion":1}"""
            )
        }
    }
}
