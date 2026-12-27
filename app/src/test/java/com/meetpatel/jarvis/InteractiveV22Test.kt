package com.meetpatel.jarvis

import com.meetpatel.jarvis.commands.CommandRouter
import com.meetpatel.jarvis.commands.JarvisAction
import com.meetpatel.jarvis.commands.MediaCommand
import com.meetpatel.jarvis.commands.RingerTarget
import com.meetpatel.jarvis.commands.SystemPanel
import com.meetpatel.jarvis.core.ConversationalBrain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InteractiveV22Test {

    @Test
    fun conversationalBrainFeelsHumanAndPersonalized() {
        val greet = ConversationalBrain.replyIfConversational("Kaise ho?", "Meet")
        assertNotNull(greet)
        assertTrue(greet!!.text.contains("Meet"))

        val joke = ConversationalBrain.replyIfConversational("Joke sunao")
        assertNotNull(joke)
        assertTrue(joke!!.text.length > 20)

        val bye = ConversationalBrain.replyIfConversational("Good night")
        assertNotNull(bye)
        assertTrue(bye!!.endConversation)
    }

    @Test
    fun chainedMultiCommandsWorkInOneUtterance() {
        val acts = CommandRouter.routeAll("Flashlight on and volume 70%")
        assertEquals(2, acts.size)
        assertTrue(acts[0] is JarvisAction.SetFlashlight)
        assertTrue(acts[1] is JarvisAction.AdjustVolume)

        val acts2 = CommandRouter.routeAll("Time aur battery batao")
        assertEquals(2, acts2.size)
    }

    @Test
    fun newPhoneControlsAndHinglishCommandsRouteProperly() {
        assertEquals(JarvisAction.SetBrightness(80), CommandRouter.route("Set brightness to 80%"))
        assertEquals(JarvisAction.SetRingerMode(RingerTarget.SILENT), CommandRouter.route("Silent mode"))
        assertEquals(JarvisAction.MediaControl(MediaCommand.NEXT), CommandRouter.route("Agla gaana"))
        assertEquals(JarvisAction.MediaControl(MediaCommand.PAUSE), CommandRouter.route("Gaana roko"))
        assertEquals(JarvisAction.OpenSystemPanel(SystemPanel.WIFI), CommandRouter.route("WiFi kholo"))
        assertEquals(JarvisAction.OpenSystemPanel(SystemPanel.BLUETOOTH), CommandRouter.route("Bluetooth settings"))
        assertTrue(CommandRouter.route("Camera kholo") is JarvisAction.OpenCamera)
        assertTrue(CommandRouter.route("WhatsApp kholo") is JarvisAction.OpenApp)
        assertTrue(CommandRouter.route("Rahul ko call lagao") is JarvisAction.CallContactByName)
        assertTrue(CommandRouter.route("Torch chalu karo") is JarvisAction.SetFlashlight)
        assertTrue(CommandRouter.route("10 minute ka timer lagao") is JarvisAction.SetTimer)
        assertTrue(CommandRouter.route("Play lo-fi beats on youtube") is JarvisAction.SearchWeb)
        assertTrue(CommandRouter.route("Play lo-fi beats on youtube")!!.requiresConfirmation)
    }
}
