package com.example

import com.example.device.CpuCoreInfo
import com.example.device.FullDeviceInfoCollector
import org.junit.Assert.assertEquals
import org.junit.Test

class DeviceHardwareInfoTest {

    @Test
    fun `formatFrequencyKhz formats MHz and GHz cleanly`() {
        assertEquals("N/A", FullDeviceInfoCollector.formatFrequencyKhz(null))
        assertEquals("N/A", FullDeviceInfoCollector.formatFrequencyKhz(0L))
        assertEquals("691 MHz", FullDeviceInfoCollector.formatFrequencyKhz(691_200L))
        assertEquals("999 MHz", FullDeviceInfoCollector.formatFrequencyKhz(999_000L))
        assertEquals("1.00 GHz", FullDeviceInfoCollector.formatFrequencyKhz(1_000_000L))
        assertEquals("2.84 GHz", FullDeviceInfoCollector.formatFrequencyKhz(2_841_600L))
    }

    @Test
    fun `formatVulkanVersion unpacks Android Vulkan packed version integer`() {
        // Vulkan 1.3.0 -> (1 << 22) | (3 << 12) | 0
        val v130 = (1 shl 22) or (3 shl 12) or 0
        assertEquals("1.3.0", FullDeviceInfoCollector.formatVulkanVersion(v130))

        // Vulkan 1.1.0 -> (1 << 22) | (1 << 12) | 0
        val v110 = (1 shl 22) or (1 shl 12) or 0
        assertEquals("1.1.0", FullDeviceInfoCollector.formatVulkanVersion(v110))

        assertEquals("Unavailable", FullDeviceInfoCollector.formatVulkanVersion(0))
    }

    @Test
    fun `cpu core utilizationFraction clamps between 0 and 1`() {
        val midCore = CpuCoreInfo(index = 0, currentKhz = 1_500_000L, minKhz = 500_000L, maxKhz = 2_500_000L, governor = "schedutil")
        assertEquals(0.5f, midCore.utilizationFraction(), 0.001f)

        val unknownCore = CpuCoreInfo(index = 1, currentKhz = null, minKhz = 500_000L, maxKhz = 2_500_000L, governor = null)
        assertEquals(0f, unknownCore.utilizationFraction(), 0.001f)

        val cappedCore = CpuCoreInfo(index = 2, currentKhz = 3_000_000L, minKhz = 500_000L, maxKhz = 2_500_000L, governor = "performance")
        assertEquals(1f, cappedCore.utilizationFraction(), 0.001f)
    }
}
