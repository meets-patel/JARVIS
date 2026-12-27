package com.meetpatel.jarvis

import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.meetpatel.jarvis.data.db.JarvisDatabase
import com.meetpatel.jarvis.data.db.ReminderEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class JarvisDeviceSmokeTest {

    @Test
    fun appDoesNotRequestInternetPermission() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val info = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS)
        val perms = info.requestedPermissions?.toList().orEmpty()
        assertFalse("App must not request INTERNET permission!", perms.contains("android.permission.INTERNET"))
        assertFalse("App must not request ACCESS_NETWORK_STATE!", perms.contains("android.permission.ACCESS_NETWORK_STATE"))
    }

    @Test
    fun reminderPersistenceRoundTrip() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, JarvisDatabase::class.java).build()
        try {
            val id = db.reminderDao().insert(
                ReminderEntity(title = "Test hydration", triggerAtMillis = System.currentTimeMillis() + 60_000L)
            )
            val saved = db.reminderDao().getById(id)
            assertEquals("Test hydration", saved?.title)
            db.reminderDao().setCompleted(id, true)
            assertEquals(true, db.reminderDao().getById(id)?.completed)
        } finally {
            db.close()
        }
    }
}
