package com.nizamsumara.qrnest.data.history;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/** Original form fields use keyed JSON strings, including the Wi-Fi security and hidden flag. */
@Entity(tableName = "created_qr")
public class HistoryRecord {
    @PrimaryKey(autoGenerate = true) public long id;
    @NonNull public String qrType = "";
    @NonNull public String originalInput = "{}";
    @NonNull public String payload = "";
    public long createdAt;
    public long updatedAt;
    @NonNull public String pattern = "CLASSIC";
    public int foreground = 0xff000000;
    public int background = 0xffffffff;
    public int foregroundOpacity = 100;
    public int backgroundOpacity = 100;
    public boolean gradientEnabled;
    public int gradientStart = 0xff101827;
    public int gradientEnd = 0xff495b73;
    public int gradientOpacity = 100;
    @NonNull public String gradientDirection = "HORIZONTAL";
    /** Stable bundled symbol key, independent of numeric Android resource IDs. */
    @Nullable public String bundledLogo;
    @Nullable public String importedLogo;
    public float logoPercent = 18f;
    @NonNull public String logoBacking = "NONE";
}
