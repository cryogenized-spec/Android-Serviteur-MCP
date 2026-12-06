package org.serviteur.android

import android.content.Context
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteDatabase
import android.content.ContentValues
import org.json.JSONArray
import org.json.JSONObject

/** Local, explicitly recorded motion observations. No coordinates, app usage or identifiers. */
class ContextStore(context: Context): SQLiteOpenHelper(context.applicationContext, "physical_context.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE observations (id INTEGER PRIMARY KEY, time_ms INTEGER NOT NULL, kind TEXT NOT NULL, payload TEXT NOT NULL)")
        db.execSQL("CREATE INDEX observations_time ON observations(time_ms)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        error("No migration defined")
    }
    fun append(kind: String, payload: JSONObject) {
        require(kind == "motion" && payload.toString().length <= 4096)
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.insertOrThrow("observations", null, ContentValues().apply {
                put("time_ms", now); put("kind", kind); put("payload", payload.toString())
            })
            prune(db, now)
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    private fun prune(db: SQLiteDatabase, now: Long) {
        db.delete("observations", "time_ms < ?", arrayOf((now - 30L * 86400000).toString()))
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
        return JSONObject().put("observations",rows).put("retentionDays",30).put("limit",limit)
    }
    fun clearAll() { writableDatabase.delete("observations",null,null) }
}
