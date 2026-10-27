package my.ums.nunulo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        PlantEntity::class, LookAlikeEntity::class, CitationEntity::class, PlantCitationEntity::class,
        PendingSightingEntity::class,
    ],
    version = 5,
    exportSchema = false,
)
abstract class NunuLoDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun pendingSightingDao(): PendingSightingDao

    companion object {
        fun create(context: Context): NunuLoDatabase =
            Room.databaseBuilder(context, NunuLoDatabase::class.java, "nunulo.db")
                // Keeps sightings still waiting to upload when adding the owner column.
                .addMigrations(object : Migration(4, 5) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN ownerId TEXT")
                    }
                })
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
