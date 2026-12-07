package com.feoffapp.catalandict.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import java.io.File

/**
 * Read-only access to assets/dictionary.db (built by parser/scripts/build_db.py).
 *
 * The DB is copied out of the APK on first launch and again whenever the app is
 * re-installed/updated, so rebuilding the DB + reinstalling the app is all it takes
 * to ship new data. Tabs are fully data-driven: see the `tabs` / `entry_tabs` tables.
 */
class DictionaryDb private constructor(private val db: SQLiteDatabase) {

    fun search(raw: String, limit: Int = 60): List<SearchResult> {
        val q = Normalizer.normalize(raw)
        if (q.isEmpty()) return emptyList()
        // Prefix range scan on the term index; exact matches get a 100-point bonus.
        val sql = """
            SELECT e.id, e.headword, e.homograph, e.pos, e.summary,
                   s.kind, s.display, s.info,
                   MIN(s.rank + CASE WHEN s.term = ?1 THEN 0 ELSE 100 END) AS score,
                   length(s.term) AS tlen
            FROM search_index s JOIN entries e ON e.id = s.entry_id
            WHERE s.term >= ?1 AND s.term < ?2
            GROUP BY e.id
            ORDER BY score, tlen, e.norm, e.homograph
            LIMIT $limit
        """.trimIndent()
        val results = db.rawQuery(sql, arrayOf(q, q + "￿")).use { c ->
            buildList {
                while (c.moveToNext()) {
                    add(
                        SearchResult(
                            entryId = c.getLong(0),
                            headword = c.getString(1),
                            homograph = if (c.isNull(2)) null else c.getInt(2),
                            pos = c.getStringOrNull(3),
                            summary = c.getStringOrNull(4),
                            matchKind = c.getString(5),
                            matchDisplay = c.getStringOrNull(6),
                            matchInfo = c.getStringOrNull(7),
                        )
                    )
                }
            }
        }
        // Compound verb forms ("vam anar", "he menjat"): fall back to the last word
        if (results.isEmpty() && ' ' in q) return search(q.substringAfterLast(' '), limit)
        return results
    }

    fun entry(id: Long): EntryDetails? {
        val head = db.rawQuery(
            "SELECT headword, homograph, pos FROM entries WHERE id = ?", arrayOf(id.toString())
        ).use { c ->
            if (!c.moveToFirst()) return null
            Triple(c.getString(0), if (c.isNull(1)) null else c.getInt(1), c.getStringOrNull(2))
        }
        val tabs = db.rawQuery(
            """
            SELECT t.key, t.title, COALESCE(et.format, t.format), et.content
            FROM entry_tabs et JOIN tabs t ON t.key = et.tab_key
            WHERE et.entry_id = ?
            ORDER BY t.sort_order, t.key
            """.trimIndent(),
            arrayOf(id.toString()),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(EntryTab(c.getString(0), c.getString(1), c.getString(2), c.getString(3)))
            }
        }
        return EntryDetails(id, head.first, head.second, head.third, tabs)
    }

    /** Verbs available to the conjugation drill (see drill_verbs in build_db.py). */
    fun drillVerbs(commonOnly: Boolean): List<DrillVerb> =
        db.rawQuery(
            "SELECT entry_id, infinitive, translation FROM drill_verbs WHERE common = 1 OR ? = 0",
            arrayOf(if (commonOnly) "1" else "0"),
        ).use { c ->
            buildList {
                while (c.moveToNext()) add(DrillVerb(c.getLong(0), c.getString(1), c.getStringOrNull(2) ?: ""))
            }
        }

    fun drillVerbCounts(): Pair<Int, Int> =
        db.rawQuery("SELECT sum(common), count(*) FROM drill_verbs", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) to c.getInt(1) else 0 to 0
        }

    fun conjugation(entryId: Long): Conjugation? =
        db.rawQuery(
            "SELECT content FROM entry_tabs WHERE entry_id = ? AND tab_key = 'conjugation'",
            arrayOf(entryId.toString()),
        ).use { c -> if (c.moveToFirst()) Conjugation.parse(c.getString(0)) else null }

    /** Entry ids for an exact headword (used to follow links between entries). */
    fun findHeadword(word: String): Long? =
        db.rawQuery(
            "SELECT id FROM entries WHERE norm = ? ORDER BY homograph LIMIT 1",
            arrayOf(Normalizer.normalize(word)),
        ).use { c -> if (c.moveToFirst()) c.getLong(0) else null }

    companion object {
        private const val ASSET = "dictionary.db"

        @Volatile
        private var instance: DictionaryDb? = null

        fun get(context: Context): DictionaryDb =
            instance ?: synchronized(this) {
                instance ?: open(context.applicationContext).also { instance = it }
            }

        @Suppress("DEPRECATION")
        private fun open(ctx: Context): DictionaryDb {
            val file = ctx.getDatabasePath(ASSET)
            val prefs = ctx.getSharedPreferences("dictionary_db", Context.MODE_PRIVATE)
            val stamp = ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
            if (!file.exists() || prefs.getLong("installed_stamp", -1L) != stamp) {
                file.parentFile?.mkdirs()
                val tmp = File(file.path + ".tmp")
                ctx.assets.open(ASSET).use { input -> tmp.outputStream().use { input.copyTo(it) } }
                listOf("", "-journal", "-wal", "-shm").forEach { File(file.path + it).delete() }
                tmp.renameTo(file)
                prefs.edit().putLong("installed_stamp", stamp).apply()
            }
            return DictionaryDb(SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY))
        }
    }
}

private fun android.database.Cursor.getStringOrNull(i: Int): String? = if (isNull(i)) null else getString(i)
