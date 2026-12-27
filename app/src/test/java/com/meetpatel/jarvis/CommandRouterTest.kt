package com.meetpatel.jarvis

import com.meetpatel.jarvis.commands.ActionRisk
import com.meetpatel.jarvis.commands.CommandRouter
import com.meetpatel.jarvis.commands.JarvisAction
import com.meetpatel.jarvis.commands.VolumeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandRouterTest {

    @Test
    fun wakeOnlyEnglishDetected() {
        val res = CommandRouter.parseWakePhrase("Hey Jarvis")
        assertTrue(res.detected)
        assertEquals("", res.trailingCommand)
    }

    @Test
    fun wakePlusCommandDetected() {
        val res = CommandRouter.parseWakePhrase("Hey Jarvis, what time is it?")
        assertTrue(res.detected)
        assertEquals("what time is it?", res.trailingCommand)
    }

    @Test
    fun wakeHindiAndGujaratiDetected() {
        assertTrue(CommandRouter.parseWakePhrase("सुनो जार्विस समय क्या है").detected)
        assertTrue(CommandRouter.parseWakePhrase("હે જાર્વિસ બેટરી").detected)
    }

    @Test
    fun routesTimeDateBatteryAndDeviceInfo() {
        assertTrue(CommandRouter.route("What time is it?") is JarvisAction.TellTime)
        assertTrue(CommandRouter.route("Today's date") is JarvisAction.TellDate)
        assertTrue(CommandRouter.route("Battery level") is JarvisAction.TellBattery)
        assertTrue(CommandRouter.route("Device info") is JarvisAction.TellDeviceInfo)
        assertTrue(CommandRouter.route("Hey Jarvis battery") is JarvisAction.TellBattery)
    }

    @Test
    fun routesHindiAndGujaratiCommands() {
        assertTrue(CommandRouter.route("टॉर्च चालू करो") is JarvisAction.SetFlashlight)
        assertTrue(CommandRouter.route("ટોર્ચ બંધ") is JarvisAction.SetFlashlight)
        assertTrue(CommandRouter.route("बैटरी") is JarvisAction.TellBattery)
        assertTrue(CommandRouter.route("આજની તારીખ") is JarvisAction.TellDate)
    }

    @Test
    fun routesFlashlightAndVolume() {
        assertEquals(JarvisAction.SetFlashlight(true), CommandRouter.route("Turn on the flashlight"))
        assertEquals(JarvisAction.SetFlashlight(false), CommandRouter.route("Flashlight off"))
        assertEquals(JarvisAction.AdjustVolume(VolumeMode.SET_PERCENT, 70), CommandRouter.route("Set volume to 70%"))
        assertEquals(JarvisAction.AdjustVolume(VolumeMode.MUTE), CommandRouter.route("mute volume"))
    }

    @Test
    fun routesReminderAlarmTimerNoteTask() {
        val rem = CommandRouter.route("Remind me in 15 minutes to drink water", nowMillis = 1_000_000L)
        assertTrue(rem is JarvisAction.CreateReminder)
        assertEquals("drink water", (rem as JarvisAction.CreateReminder).title)
        assertEquals(1_000_000L + 15 * 60_000L, rem.triggerAtMillis)

        val alarm = CommandRouter.route("Set an alarm for 6:30 am for gym")
        assertTrue(alarm is JarvisAction.SetAlarm)
        assertEquals(6, (alarm as JarvisAction.SetAlarm).hour)
        assertEquals(30, alarm.minute)

        val timer = CommandRouter.route("Set timer for 5 minutes")
        assertTrue(timer is JarvisAction.SetTimer)
        assertEquals(300, (timer as JarvisAction.SetTimer).seconds)

        assertTrue(CommandRouter.route("Take a note buy USB-C cable") is JarvisAction.CreateNote)
        assertTrue(CommandRouter.route("Add task finish project report") is JarvisAction.CreateTask)
    }

    @Test
    fun sensitiveActionsAlwaysRequireConfirmation() {
        val dial = CommandRouter.route("Call 9876543210")
        assertNotNull(dial)
        assertTrue(dial is JarvisAction.OpenDialer)
        assertEquals(ActionRisk.SENSITIVE, dial!!.risk)
        assertTrue(dial.requiresConfirmation)

        val sms = CommandRouter.route("SMS 9876543210 saying Hello")
        assertTrue(sms is JarvisAction.OpenMessageComposer)
        assertTrue(sms!!.requiresConfirmation)

        val nav = CommandRouter.route("Navigate to Ahmedabad station")
        assertTrue(nav is JarvisAction.OpenNavigation)
        assertTrue(nav!!.requiresConfirmation)

        val url = CommandRouter.route("Open website example.com")
        assertTrue(url is JarvisAction.OpenBrowser)
        assertTrue(url!!.requiresConfirmation)

        val mem = CommandRouter.route("Remember that my favorite color is cyan")
        assertTrue(mem is JarvisAction.SaveMemorySuggestion)
        assertTrue(mem!!.requiresConfirmation)
    }

    @Test
    fun generalQuestionsRouteToLlmAsNull() {
        assertNull(CommandRouter.route("Explain quantum entanglement simply"))
        assertNull(CommandRouter.route("Write a poem about Ahmedabad"))
    }

    @Test
    fun safeActionsDoNotRequireConfirmation() {
        assertFalse(JarvisAction.TellTime.requiresConfirmation)
        assertFalse(JarvisAction.TellBattery.requiresConfirmation)
        assertFalse(JarvisAction.SetFlashlight(true).requiresConfirmation)
    }
}
