package com.muvi.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Migration chain test: oldest shipped shape (v1 media/downloads) -> v10, data survives. */
@RunWith(AndroidJUnit4::class)
class MuviDbMigrationTest {
    @Test fun migrateV1ToV10KeepsRowsAndEncryptsLegacyPassword() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        ctx.deleteDatabase("muvi.db")
        val file: File = ctx.getDatabasePath("muvi.db"); file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL("CREATE TABLE media_items(id TEXT PRIMARY KEY, type TEXT NOT NULL, source TEXT NOT NULL, title TEXT NOT NULL, uri TEXT NOT NULL UNIQUE, mime TEXT, size INTEGER NOT NULL, duration INTEGER NOT NULL, date_added INTEGER NOT NULL, folder TEXT, artist TEXT, album TEXT)")
            db.execSQL("CREATE TABLE downloads(id TEXT PRIMARY KEY, source_url TEXT NOT NULL, file_name TEXT NOT NULL, state TEXT NOT NULL, bytes_downloaded INTEGER NOT NULL, total_bytes INTEGER, error TEXT, created_at INTEGER NOT NULL, output_uri TEXT, kind TEXT NOT NULL)")
            db.execSQL("INSERT INTO media_items VALUES('1','VIDEO','LOCAL_SCAN','T','content://x',NULL,1,1000,1,NULL,NULL,NULL)")
            db.version = 1
        }
        val helper = MuviDb(ctx)
        helper.writableDatabase.use { db ->
            assertEquals(10, db.version)
            db.rawQuery("SELECT title,last_played_at FROM media_items WHERE id='1'", null).use { c ->
                assertTrue(c.moveToFirst()); assertEquals("T", c.getString(0))
            }
            db.execSQL("INSERT INTO network_servers VALUES('s','NAS','SMB','192.168.1.2',445,'u','plainpw',0,1)")
        }
        kotlinx.coroutines.runBlocking {
            val servers = helper.networkServers()
            assertEquals("plainpw", servers.single().password)
        }
        helper.readableDatabase.rawQuery("SELECT password FROM network_servers WHERE id='s'", null).use { c ->
            assertTrue(c.moveToFirst()); assertTrue(c.getString(0).startsWith("enc:v1:"))
        }
        helper.close(); ctx.deleteDatabase("muvi.db")
    }
}
