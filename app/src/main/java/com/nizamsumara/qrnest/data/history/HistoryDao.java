package com.nizamsumara.qrnest.data.history;

import androidx.room.*;
import androidx.lifecycle.LiveData;
import java.util.List;

@Dao
public interface HistoryDao {
    @Insert long insert(HistoryRecord record);
    @Update int update(HistoryRecord record);
    @Query("SELECT * FROM created_qr ORDER BY id DESC") List<HistoryRecord> newestFirst();
    @Query("SELECT * FROM created_qr ORDER BY id DESC LIMIT 10") LiveData<List<HistoryRecord>> observeNewestFirst();
    @Query("SELECT * FROM created_qr WHERE id = :id") HistoryRecord find(long id);
    @Query("DELETE FROM created_qr WHERE id = :id") int delete(long id);
    @Query("DELETE FROM created_qr") void clear();
    @Query("DELETE FROM created_qr WHERE id IN (SELECT id FROM created_qr ORDER BY id DESC LIMIT -1 OFFSET 10)") void trim();
    @Query("SELECT importedLogo FROM created_qr WHERE importedLogo IS NOT NULL") List<String> logoFiles();
}
