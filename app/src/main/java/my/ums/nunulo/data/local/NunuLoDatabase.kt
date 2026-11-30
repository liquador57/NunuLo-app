package my.ums.nunulo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/*
 * The app's local SQLite database, managed by Room. Room is used because the app must work in the field without
 * signal: the verified library is cached here for offline browsing, sightings are queued here until they can be
 * uploaded, and the Personal Workspace (bookmarks, notes, searches) is saved here first. Room checks SQL queries at
 * compile time and returns Flows that update the UI automatically when a table changes.
 */

/**
 * Lists every table (entity) and DAO. Bump `version` and add a Migration whenever a table changes, otherwise
 * existing installs would lose data.
 */
@Database(
    entities = [
        PlantEntity::class, LookAlikeEntity::class, CitationEntity::class, PlantCitationEntity::class,
        PendingSightingEntity::class, SavedItemEntity::class, SearchEntity::class,
        NameVariantEntity::class, ReferenceLocalityEntity::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class NunuLoDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun pendingSightingDao(): PendingSightingDao
    abstract fun workspaceDao(): WorkspaceDao

    companion object {
        /**
         * Opens `nunulo.db` with the migrations below, which keep queued sightings and workspace data when the app
         * updates. Any version change without a migration (upgrades from versions older than 4, or a downgrade)
         * makes Room drop and recreate ALL tables: the library is re-downloaded from Supabase, but queued sightings
         * and unsynced bookmarks on the phone would be lost. So every future schema change needs a Migration.
         */
        fun create(context: Context): NunuLoDatabase =
            Room.databaseBuilder(context, NunuLoDatabase::class.java, "nunulo.db")
                // Keeps sightings still waiting to upload when adding the owner column.
                .addMigrations(object : Migration(4, 5) {
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN ownerId TEXT")
                    }
                }, object : Migration(5, 6) {
                    // Personal Workspace tables; queued sightings are kept.
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS saved_items (plantId INTEGER NOT NULL, remoteId INTEGER, note TEXT, " +
                                "updatedAt INTEGER NOT NULL, pending INTEGER NOT NULL, deleted INTEGER NOT NULL, PRIMARY KEY(plantId))"
                        )
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS search_history (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "query TEXT NOT NULL, createdAt INTEGER NOT NULL, uploaded INTEGER NOT NULL)"
                        )
                    }
                }, object : Migration(6, 7) {
                    // Library filters and approved local names (the library is re-downloaded on start).
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE plants ADD COLUMN ailmentTags TEXT")
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS name_variants (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                                "plantId INTEGER NOT NULL, localName TEXT NOT NULL, district TEXT, sourcePerson TEXT)"
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_name_variants_plantId ON name_variants (plantId)")
                    }
                }, object : Migration(7, 8) {
                    // Upload progress per queued sighting (stops duplicate sightings on retry).
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN serverSightingId INTEGER")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN nameSaved INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN claimSaved INTEGER NOT NULL DEFAULT 0")
                    }
                }, object : Migration(8, 9) {
                    // Version 2.0.0: expert sign-off on plants, capture evidence on queued sightings, and the
                    // published-records table for the map. Queued sightings and bookmarks are kept.
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE plants ADD COLUMN reviewedByLabel TEXT")
                        db.execSQL("ALTER TABLE plants ADD COLUMN reviewedAt TEXT")
                        db.execSQL("ALTER TABLE plants ADD COLUMN reviewIsDemo INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN contextPhotoPath TEXT")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN uploadedContextPath TEXT")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN photoSource TEXT")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN locationSource TEXT")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN gpsAccuracyM REAL")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN isMockLocation INTEGER NOT NULL DEFAULT 0")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN capturedAt INTEGER")
                        db.execSQL("ALTER TABLE pending_sightings ADD COLUMN habitat TEXT")
                        db.execSQL(
                            "CREATE TABLE IF NOT EXISTS reference_localities (id INTEGER NOT NULL, plantId INTEGER NOT NULL, " +
                                "sourceType TEXT NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL, " +
                                "precision TEXT NOT NULL, localityText TEXT, label TEXT NOT NULL, eventYear INTEGER, " +
                                "gbifKey INTEGER, PRIMARY KEY(id))"
                        )
                        db.execSQL("CREATE INDEX IF NOT EXISTS index_reference_localities_plantId ON reference_localities (plantId)")
                    }
                }, object : Migration(9, 10) {
                    // Version 2.1.0: where the plant sits in its photo, so square crops keep it in view.
                    override fun migrate(db: SupportSQLiteDatabase) {
                        db.execSQL("ALTER TABLE plants ADD COLUMN imageFocusY REAL")
                    }
                })
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
