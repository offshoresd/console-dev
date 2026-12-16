package com.console.framework.core

import com.console.framework.api.ModuleState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModuleStateMachineTest {

    @Test fun allowed_transitions() {
        assertTrue(ModuleState.UNKNOWN.canTransitionTo(ModuleState.INSTALLED))
        assertTrue(ModuleState.INSTALLED.canTransitionTo(ModuleState.VERIFIED))
        assertTrue(ModuleState.VERIFIED.canTransitionTo(ModuleState.ENABLED))
        assertTrue(ModuleState.ENABLED.canTransitionTo(ModuleState.RUNNING))
        assertTrue(ModuleState.RUNNING.canTransitionTo(ModuleState.STOPPED))
        assertTrue(ModuleState.STOPPED.canTransitionTo(ModuleState.RUNNING))
        assertTrue(ModuleState.RUNNING.canTransitionTo(ModuleState.DISABLED))
        assertTrue(ModuleState.DISABLED.canTransitionTo(ModuleState.ENABLED))
        assertTrue(ModuleState.DISABLED.canTransitionTo(ModuleState.UNINSTALLING))
        assertTrue(ModuleState.UNINSTALLING.canTransitionTo(ModuleState.REMOVED))
    }

    @Test fun disallowed_transitions() {
        assertFalse(ModuleState.INSTALLED.canTransitionTo(ModuleState.ENABLED))
        assertFalse(ModuleState.INSTALLED.canTransitionTo(ModuleState.RUNNING))
        assertFalse(ModuleState.ENABLED.canTransitionTo(ModuleState.STOPPED))
        assertFalse(ModuleState.RUNNING.canTransitionTo(ModuleState.ENABLED))
        assertFalse(ModuleState.RUNNING.canTransitionTo(ModuleState.REMOVED))
        assertFalse(ModuleState.REMOVED.canTransitionTo(ModuleState.INSTALLED))
        assertFalse(ModuleState.REMOVED.canTransitionTo(ModuleState.REMOVED))
        assertFalse(ModuleState.UNKNOWN.canTransitionTo(ModuleState.RUNNING))
    }

    @Test fun can_start_when_enabled_or_stopped() {
        for (s in ModuleState.entries) {
            if (s == ModuleState.ENABLED || s == ModuleState.STOPPED) assertTrue(s.canStart) else assertFalse(s.canStart)
        }
    }
}
