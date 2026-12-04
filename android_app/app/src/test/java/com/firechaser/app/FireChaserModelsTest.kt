package com.firechaser.app

import com.firechaser.app.model.AppSettings
import com.firechaser.app.model.RobotTelemetry
import org.junit.Assert.*
import org.junit.Test

class FireChaserModelsTest {

    @Test
    fun normalizedMdnsHost_stripsLocalSuffixAndWhitespace() {
        val settings = AppSettings(mdnsHostname = "  FireChaser-Bot.LOCAL  ")
        assertEquals("firechaser-bot", settings.normalizedMdnsHost)
    }

    @Test
    fun normalizedMdnsHost_fallsBackToDefaultWhenBlank() {
        val settings = AppSettings(mdnsHostname = "   ")
        assertEquals("firechaser", settings.normalizedMdnsHost)
    }

    @Test
    fun inPinMask_decodesFourDigitalMotorInputs() {
        // IN1=1 (bit 0), IN2=0 (bit 1), IN3=0 (bit 2), IN4=1 (bit 3) -> mask = 1 + 8 = 9 (Skid Right)
        val t = RobotTelemetry(inPinsMask = 9, leftMotorDir = 1, rightMotorDir = -1)
        assertTrue(t.in1High)
        assertFalse(t.in2High)
        assertFalse(t.in3High)
        assertTrue(t.in4High)
    }

    @Test
    fun appSettings_defaultsMatchFourPinHardwareSpec() {
        val defaults = AppSettings()
        assertTrue(defaults.relayActiveLow)
        assertTrue(defaults.flameCloseActiveLow)
        assertTrue(defaults.buzzerEnabled)
        assertTrue(defaults.phoneAlarmEnabled)
        assertEquals(81, defaults.websocketPort)
        assertEquals("192.168.4.1", defaults.fallbackHost)
        assertEquals(45, defaults.pumpMaxRunSec)
    }
}
