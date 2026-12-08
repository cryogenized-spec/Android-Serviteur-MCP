package org.serviteur.android

import android.content.Context
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteDatabase
import android.content.ContentValues
import org.json.JSONArray
import org.json.JSONObject

/** Local, bounded, user-controlled physical context. No automatic location collection. */
class ContextStore(context: Context): SQLiteOpenHelper(context.applicationContext, "physical_context.db", null, 1) {
    private val historyPrefs = context.applicationContext.getSharedPreferences("serviteur_history",Context.MODE_PRIVATE)
    fun retentionDays(): Int = historyPrefs.getInt("retention_days",30).coerceIn(1,365)
    fun settings(): JSONObject = JSONObject()
        .put("retentionDays",retentionDays())
        .put("maxObservations",10000)
        .put("storedLocally",true)
        .put("locationCollection","explicit action only")
    fun setRetentionDays(days: Int): JSONObject {
        require(days in 1..365)
        check(historyPrefs.edit().putInt("retention_days",days).commit())
        val db = writableDatabase
        db.beginTransaction()
        try { prune(db,System.currentTimeMillis()); db.setTransactionSuccessful() }
        finally { db.endTransaction() }
        return settings()
    }
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE observations (id INTEGER PRIMARY KEY, time_ms INTEGER NOT NULL, kind TEXT NOT NULL, payload TEXT NOT NULL)")
        db.execSQL("CREATE INDEX observations_time ON observations(time_ms)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No migration defined")
    }
    /**
     * time_ms indexes when the observation actually occurred, not when it was
     * eventually delivered by Google Play services. The receipt time remains
     * independently available in the JSON payload when relevant.
     */
    fun append(kind: String, payload: JSONObject, observedAtMs: Long = System.currentTimeMillis()) {
        require(kind in setOf("motion","orientation","location","manual") && payload.toString().length <= 4096)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        require(observedAtMs in 1..now) { "Invalid observation time" }
        db.beginTransaction()
        try {
            db.insertOrThrow("observations", null, ContentValues().apply {
                put("time_ms", observedAtMs); put("kind", kind); put("payload", payload.toString())
            })
            prune(db, now)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    private fun prune(db: SQLiteDatabase, now: Long) {
        db.delete("observations", "time_ms < ?", arrayOf((now - retentionDays().toLong() * 86400000).toString()))
        db.execSQL("DELETE FROM observations WHERE id NOT IN (SELECT id FROM observations ORDER BY id DESC LIMIT 10000)")
    }
    fun recent(since: Long, limit: Int): JSONObject {
        require(since >= 0 && limit in 1..200)
        val db = writableDatabase
        prune(db, System.currentTimeMillis())
        val rows = JSONArray()
        db.query("observations", arrayOf("time_ms","kind","payload"), "time_ms >= ?", arrayOf(since.toString()), null,null,"time_ms DESC,id DESC",limit.toString()).use { c ->
            while (c.moveToNext()) rows.put(JSONObject().put("timeUnixMs",c.getLong(0)).put("kind",c.getString(1)).put("observation",JSONObject(c.getString(2))))
        }
        return JSONObject().put("observations",rows).put("retentionDays",retentionDays()).put("limit",limit)
    }
    fun summary(since: Long): JSONObject {
        require(since >= 0)
        val result = JSONObject()
        val groups = mutableMapOf<String, Int>()
        var count = 0
        var lastTime = 0L
        val db = writableDatabase
        prune(db,System.currentTimeMillis())
        db.query("observations",arrayOf("time_ms","kind","payload"),"time_ms >= ?",arrayOf(since.toString()),
            null,null,"time_ms DESC","10000").use { c ->
            while (c.moveToNext()) {
                count++
                if (lastTime == 0L) lastTime = c.getLong(0)
                val kind = if (c.getString(1) == "motion") runCatching { JSONObject(c.getString(2)).optString("activity","unknown") }.getOrDefault("unknown") else "recorded_" + c.getString(1)
                groups[kind] = (groups[kind] ?: 0) + 1
            }
        }
        result.put("count",count).put("lastObservationUnixMs",if (lastTime == 0L) JSONObject.NULL else lastTime)
            .put("source","classified observations; counts do not represent duration")
            .put("sinceUnixMs",since)
        val categories = JSONArray()
        for ((label,n) in groups.toSortedMap()) categories.put(JSONObject().put("activity",label).put("samples",n))
        return result.put("categories",categories).put("retentionDays",retentionDays())
    }
    fun clearAll() { writableDatabase.delete("observations",null,null) }
}
