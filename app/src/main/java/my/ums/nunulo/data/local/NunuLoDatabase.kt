package my.ums.nunulo.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PlantEntity::class, LookAlikeEntity::class, CitationEntity::class, PlantCitationEntity::class,
        PendingSightingEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class NunuLoDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao
    abstract fun pendingSightingDao(): PendingSightingDao

    companion object {
        fun create(context: Context): NunuLoDatabase =
            Room.databaseBuilder(context, NunuLoDatabase::class.java, "nunulo.db")
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
