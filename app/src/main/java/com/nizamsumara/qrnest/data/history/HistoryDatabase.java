package com.nizamsumara.qrnest.data.history;

import androidx.room.Database;
import androidx.room.RoomDatabase;

@Database(entities = HistoryRecord.class, version = 1, exportSchema = true)
public abstract class HistoryDatabase extends RoomDatabase {
    public abstract HistoryDao history();
}
