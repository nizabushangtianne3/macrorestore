package dev.niza.macrorestore.action

import kotlin.test.Test
import kotlin.test.assertEquals

/** 三星 Routines 两个代际的内容提供者方法名（照 MacroDroid 对 Routines 的调用方式）。 */
class SamsungRoutinesTest {
    @Test
    fun providerMethodsFollowRoutineAppGeneration() {
        assertEquals("start_manual_routine", SamsungRoutines.methodFor("start", legacy = false))
        assertEquals("end_manual_routine", SamsungRoutines.methodFor("stop", legacy = false))
        assertEquals("toggle_manual_routine", SamsungRoutines.methodFor("toggle", legacy = false))
        assertEquals("start_manual_routine", SamsungRoutines.methodFor("restart", legacy = false))
        assertEquals("run_routine", SamsungRoutines.methodFor("start", legacy = true))
        assertEquals("stop_routine", SamsungRoutines.methodFor("stop", legacy = true))
        assertEquals("run_routine", SamsungRoutines.methodFor("toggle", legacy = true))
    }
}
