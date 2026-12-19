package com.droiddeck.launcher.session

import org.junit.Assert.assertEquals
import org.junit.Test

class CrashVerdictTest {
    private fun verdict(vararg lines: String) = CrashVerdict.find(lines.asSequence()).verdict

    @Test fun namesEachKindOfFailure() {
        assertEquals(CrashVerdict.GPU_HANG, verdict("err:   DxvkSubmissionQueue: Command submission failed: VK_ERROR_DEVICE_LOST"))
        assertEquals(CrashVerdict.DRIVER, verdict("err:   vkCreateDevice: VK_ERROR_FEATURE_NOT_PRESENT"))
        assertEquals(CrashVerdict.MEMORY, verdict("err:   DxvkMemoryAllocator: VK_ERROR_OUT_OF_DEVICE_MEMORY"))
        assertEquals(CrashVerdict.GAME, verdict("Unhandled Exception: EXCEPTION_ACCESS_VIOLATION reading address 0x0"))
    }

    @Test fun theCauseOutranksTheCrashItLeadsTo() {
        assertEquals(CrashVerdict.GPU_HANG, verdict("Fatal error!", "VK_ERROR_DEVICE_LOST", "EXCEPTION_ACCESS_VIOLATION"))
    }

    @Test fun ignoresNoiseOfAHealthyRun() {
        assertEquals(CrashVerdict.UNKNOWN, verdict("err:nsi:x", "err:hid:y", "VK_ERROR_OUT_OF_DATE_KHR", "VK_ERROR_FORMAT_NOT_SUPPORTED", "info:  Feature level: D3D_FEATURE_LEVEL_11_0"))
    }
}
