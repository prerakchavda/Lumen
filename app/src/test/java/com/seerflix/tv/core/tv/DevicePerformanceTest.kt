package com.seerflix.tv.core.tv

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevicePerformanceTest {
    private val gb = 1024L * 1024 * 1024

    @Test
    fun `2 GB sticks are low-end`() {
        assertTrue(DevicePerformance.classify(isLowRamDevice = false, totalRamBytes = (1.9 * gb).toLong(), cpuCores = 4))
        assertTrue(DevicePerformance.classify(isLowRamDevice = false, totalRamBytes = (1.4 * gb).toLong(), cpuCores = 4))
    }

    @Test
    fun `system low-RAM flag or a dual-core CPU is low-end`() {
        assertTrue(DevicePerformance.classify(isLowRamDevice = true, totalRamBytes = 4 * gb, cpuCores = 8))
        assertTrue(DevicePerformance.classify(isLowRamDevice = false, totalRamBytes = 4 * gb, cpuCores = 2))
    }

    @Test
    fun `3 GB and up with four or more cores is not low-end`() {
        assertFalse(DevicePerformance.classify(isLowRamDevice = false, totalRamBytes = 3 * gb, cpuCores = 4))
        assertFalse(DevicePerformance.classify(isLowRamDevice = false, totalRamBytes = 4 * gb, cpuCores = 4))
    }

    @Test
    fun `unknown RAM does not count as low-end`() {
        assertFalse(DevicePerformance.classify(isLowRamDevice = false, totalRamBytes = 0, cpuCores = 4))
    }
}
