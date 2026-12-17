package com.dinoe.clockwise.data

import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppDatabaseMigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        AppDatabase::class.java,
    )

    @Test
    fun migration13To14AddsRingtoneWithDefaultAndKeepsAlarmRows() {
        val dbName = "migration-13-14.db"
        helper.createDatabase(dbName, 13).apply {
            execSQL(
                "INSERT INTO alarms " +
                    "(time, enabled, fireDate, eventId, name, note, snoozedUntil, oneTime, stackId) " +
                    "VALUES (420, 1, NULL, NULL, 'Wake up', 'leave early', NULL, 0, NULL)",
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            14,
            true,
            *AppDatabase.ALL_MIGRATIONS,
        )
        migrated.query("SELECT name, ringtone FROM alarms").use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.count)
            assertEquals("Wake up", cursor.getString(0))
            assertEquals(Alarm.DEFAULT_RINGTONE, cursor.getString(1))
        }
        migrated.close()
    }

    @Test
    fun everyMigrationStepValidatesItsTargetSchema() {
        for (fromVersion in 1 until 14) {
            val toVersion = fromVersion + 1
            val dbName = "migration-$fromVersion-$toVersion.db"
            helper.createDatabase(dbName, fromVersion).close()
            helper.runMigrationsAndValidate(
                dbName,
                toVersion,
                true,
                *AppDatabase.ALL_MIGRATIONS,
            ).close()
        }
    }

    @Test
    fun fullMigrationChainFrom1To14PreservesExistingEvent() {
        val dbName = "migration-1-14.db"
        helper.createDatabase(dbName, 1).apply {
            execSQL(
                "INSERT INTO events (title, note, date, start, end) " +
                    "VALUES ('Old event', 'kept', 20000, 3600, 7200)",
            )
            close()
        }

        val migrated = helper.runMigrationsAndValidate(
            dbName,
            14,
            true,
            *AppDatabase.ALL_MIGRATIONS,
        )
        migrated.query(
            "SELECT title, note, seriesId, occurrenceIndex, reminderMinutes, allDay FROM events",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            assertEquals(1, cursor.count)
            assertEquals("Old event", cursor.getString(0))
            assertEquals("kept", cursor.getString(1))
            assertEquals(0L, cursor.getLong(2))
            assertEquals(0L, cursor.getLong(3))
            assertEquals(0L, cursor.getLong(4))
            assertEquals(0L, cursor.getLong(5))
        }
        migrated.close()
    }
}
