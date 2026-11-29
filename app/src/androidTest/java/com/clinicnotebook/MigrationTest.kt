package com.clinicnotebook

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.clinicnotebook.data.db.ClinicDatabase
import com.clinicnotebook.data.db.Migrations
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guards the exported schema (app/schemas). When the database version is raised:
 * add the migration to [Migrations.ALL] and a test here that creates the previous version with
 * [MigrationTestHelper.createDatabase] and calls [MigrationTestHelper.runMigrationsAndValidate].
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    @get:Rule
    val helper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ClinicDatabase::class.java,
    )

    @Before
    fun deleteOldDatabase() {
        ApplicationProvider.getApplicationContext<android.content.Context>().deleteDatabase(TEST_DB)
    }

    @Test
    fun version1Schema_opensWithCurrentRoomDatabase_andKeepsData() = runBlocking<Unit> {
        helper.createDatabase(TEST_DB, 1).apply {
            execSQL(
                "INSERT INTO patients (id, patient_code, name, age_years, age_recorded_on, gender, medical_history, created_at, updated_at) " +
                    "VALUES (1, 'P-00001', 'Schema Test', 30, 20000, 'FEMALE', '', 0, 0)",
            )
            close()
        }

        val db = Room.databaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ClinicDatabase::class.java,
            TEST_DB,
        ).addMigrations(*Migrations.ALL).build()
        try {
            // Room validates the on-disk schema against the entities when the database opens.
            assertEquals("Schema Test", db.patientDao().getById(1)?.name)
        } finally {
            db.close()
        }
    }

    private companion object {
        const val TEST_DB = "migration-test.db"
    }
}
