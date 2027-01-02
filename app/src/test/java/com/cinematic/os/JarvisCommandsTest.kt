package com.cinematic.os

import org.junit.Assert.assertEquals
import org.junit.Test

class JarvisCommandsTest {
    @Test fun recognizesMalayAndEnglishTabs() {
        assertEquals(JarvisCommand.OpenPage("Home"), parseJarvisCommand("Buka laman utama"))
        assertEquals(JarvisCommand.OpenPage("Music"), parseJarvisCommand("go to music"))
        assertEquals(JarvisCommand.OpenPage("Movies"), parseJarvisCommand("Buka filem"))
        assertEquals(JarvisCommand.OpenPage("Apps"), parseJarvisCommand("open apps"))
    }

    @Test fun recognizesControlPanelsAndSettings() {
        assertEquals(JarvisCommand.ControlCenter, parseJarvisCommand("buka control center"))
        assertEquals(JarvisCommand.Notifications, parseJarvisCommand("open notifications"))
        assertEquals(JarvisCommand.Settings, parseJarvisCommand("buka tetapan"))
    }

    @Test fun recognizesAppLaunchRequests() {
        assertEquals(JarvisCommand.OpenApp("YouTube"), parseJarvisCommand("buka YouTube"))
        assertEquals(JarvisCommand.OpenApp("Netflix"), parseJarvisCommand("launch Netflix"))
    }

    @Test fun recognizesMediaVolumeCommands() {
        assertEquals(JarvisCommand.VolumeUp, parseJarvisCommand("kuatkan suara"))
        assertEquals(JarvisCommand.VolumeDown, parseJarvisCommand("volume down"))
        assertEquals(JarvisCommand.Mute, parseJarvisCommand("senyapkan suara"))
        assertEquals(JarvisCommand.VolumePercent(50), parseJarvisCommand("set volume to 50%"))
        assertEquals(JarvisCommand.VolumePercent(100), parseJarvisCommand("volume 150%"))
    }

    @Test fun unknownAndCancelledRequestsDoNotBecomeActions() {
        assertEquals(JarvisCommand.Unknown, parseJarvisCommand("delete everything"))
        assertEquals(JarvisCommand.Unknown, parseJarvisCommand(""))
        assertEquals(JarvisCommand.Cancel, parseJarvisCommand("tak jadi"))
    }
}
