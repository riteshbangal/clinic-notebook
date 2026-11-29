package com.clinicnotebook.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import com.clinicnotebook.data.db.dao.ConsultationDao
import com.clinicnotebook.data.db.dao.PatientDao
import com.clinicnotebook.data.db.entity.ConsultationEntity
import com.clinicnotebook.data.db.entity.PatientEntity
import com.clinicnotebook.data.db.entity.PrescriptionEntity

@Database(
    entities = [PatientEntity::class, ConsultationEntity::class, PrescriptionEntity::class],
    version = ClinicDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class ClinicDatabase : RoomDatabase() {

    abstract fun patientDao(): PatientDao

    abstract fun consultationDao(): ConsultationDao

    companion object {
        const val VERSION = 1
        const val NAME = "clinic_notebook.db"

        /**
         * Destructive migration is deliberately NOT enabled: if a migration is missing the app fails
         * loudly instead of silently wiping clinical records.
         *
         * Phase 2 hook: an encrypted database can be introduced here by passing an encrypting
         * SupportSQLiteOpenHelper.Factory to openHelperFactory(...), plus a migration of the file.
         */
        fun build(context: Context): ClinicDatabase =
            Room.databaseBuilder(context.applicationContext, ClinicDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                .build()
    }
}

/**
 * Register every schema migration here, oldest first, e.g. `val MIGRATION_1_2 = object : Migration(1, 2) {...}`.
 * Each new version also needs a test in MigrationTest that runs it against the exported schema.
 */
object Migrations {
    val ALL: Array<Migration> = arrayOf()
}
