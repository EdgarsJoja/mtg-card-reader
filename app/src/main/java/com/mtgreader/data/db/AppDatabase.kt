package com.mtgreader.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

class Converters {
    @TypeConverter fun boardToString(b: Board): String = b.name
    @TypeConverter fun stringToBoard(s: String): Board = Board.valueOf(s)
}

@Database(
    entities = [CardEntity::class, DeckEntity::class, DeckEntryEntity::class],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun cardDao(): CardDao
    abstract fun deckDao(): DeckDao

    companion object {
        fun create(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, "mtg-reader.db").build()
    }
}
