package com.abdo.dawak.data

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.io.FileOutputStream

/**
 * The bundled medicine index: copied out of the APK once per data version, then opened
 * read-only. Nothing the user does is written here - favourites live in Room - so a data
 * update can never take user data with it.
 *
 * The copy on disk is not trusted: every open proves the file (the table is there and has
 * rows). When the proof fails the copy is replaced from the APK once, and only a second
 * failure reaches the screen.
 */
class DrugIndex(private val context: Context) {

    companion object {
        const val DB_VERSION = 39
        const val SEARCH_LIMIT = 400

        /** Words that name a salt, a carrier or a form rather than the molecule itself. */
        private val SALTFREE_STOP = setOf(
            "acid", "sodium", "potassium", "calcium", "magnesium", "zinc", "iron", "vitamin",
            "hydrogen", "water", "extract", "extracts", "oil", "oxide", "hydroxide", "sulfate",
            "sulphate", "chloride", "citrate", "tartrate", "maleate", "fumarate", "acetate",
            "phosphate", "carbonate", "nitrate", "sterile", "human", "bovine", "porcine",
            "hydrochloride", "dihydrate", "monohydrate", "anhydrous", "powder", "solution",
        )
        private const val ASSET = "drugs.db"
        private const val FILE = "dawak.db"
        private const val DRUG_COLS = "d.id, d.ar, d.en, d.sci, d.mfr, d.cls, d.route, d.price, d.srch, d.key," +
            " COALESCE((SELECT w.kind FROM withdrawn w WHERE w.drug_id = d.id), '')"

        /**
         * One lock for the file, not one per instance: the Room migration opens its own
         * DrugIndex while the repository may be opening another, and two copies writing the same
         * temporary file is how a first run loses its data.
         */
        private val INSTALL_LOCK = Any()
    }

    @Volatile private var db: SQLiteDatabase? = null

    fun open(): SQLiteDatabase {
        db?.let { if (it.isOpen) return it }
        synchronized(INSTALL_LOCK) {
            db?.let { if (it.isOpen) return it }
            val f = File(context.filesDir, FILE)
            var opened: SQLiteDatabase? = null
            if (f.exists() && f.length() > 0 && Prefs.dbVersion(context) == DB_VERSION) {
                opened = tryOpen(f)
            }
            if (opened == null) {
                install(f)
                opened = tryOpen(f)
                if (opened == null) {
                    if (f.exists() && !f.delete()) throw IllegalStateException("cannot replace $FILE")
                    Prefs.setDbVersion(context, 0)
                    install(f)
                    opened = tryOpen(f)
                }
                if (opened == null) throw IllegalStateException("the index is unreadable")
                Prefs.setDbVersion(context, DB_VERSION)
            }
            db = opened
            return opened
        }
    }

    /** Test seam: drop the handle so the next call installs the copy again. */
    @Synchronized fun closeForTest() {
        try { db?.close() } catch (_: Exception) {}
        db = null
    }

    private fun tryOpen(f: File): SQLiteDatabase? {
        var d: SQLiteDatabase? = null
        try {
            d = SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY)
            d.rawQuery("SELECT count(*) FROM drugs", null).use { c ->
                if (c.moveToNext() && c.getInt(0) > 0) return d
            }
        } catch (_: Exception) {
            // corrupt header, truncated file, not a database: fall through to a reinstall
        }
        try { d?.close() } catch (_: Exception) {}
        return null
    }

    /** Copy into a temporary file beside the live one, then rename into place. */
    private fun install(target: File) {
        val tmp = File(target.parentFile, "$FILE.tmp")
        // a journal or WAL left behind by a killed process must never be replayed onto the new copy
        dropSidecars(tmp)
        dropSidecars(target)
        try {
            context.assets.open(ASSET).use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                    }
                    out.flush()
                    out.fd.sync()
                }
            }
        } catch (e: Exception) {
            tmp.delete()
            throw IllegalStateException("db copy failed", e)
        }
        if (tmp.length() == 0L) {
            tmp.delete()
            throw IllegalStateException("db copy is empty")
        }
        // the index is built on the temporary file, so the rename is the only commit point: a
        // process killed mid-index leaves nothing half-written on the live file
        index(tmp)
        dropSidecars(tmp)
        if (!tmp.renameTo(target)) {
            if (target.exists() && !target.delete()) {
                tmp.delete()
                throw IllegalStateException("cannot replace $FILE")
            }
            if (!tmp.renameTo(target)) {
                tmp.delete()
                throw IllegalStateException("cannot install $FILE")
            }
        }
    }

    /** -journal, -wal and -shm beside a database file. */
    private fun dropSidecars(f: File) {
        listOf("${f.name}-journal", "${f.name}-wal", "${f.name}-shm").forEach {
            try { File(f.parentFile, it).delete() } catch (_: Exception) {}
        }
    }

    /** The prefix range needs this index; without it (a full disk) search still works, slower. */
    private fun index(target: File) {
        var w: SQLiteDatabase? = null
        try {
            w = SQLiteDatabase.openDatabase(target.path, null, SQLiteDatabase.OPEN_READWRITE)
            w.execSQL("CREATE INDEX IF NOT EXISTS ix_drug_srch ON drugs(srch COLLATE NOCASE)")
        } catch (_: Exception) {
        } finally {
            try { w?.close() } catch (_: Exception) {}
        }
    }

    /** Search by name, ingredient, manufacturer or class; prefixes narrow it to drug classes. */
    fun search(q: String, favoriteKeys: List<String>?): List<Drug> {
        val d = open()
        if (favoriteKeys != null && favoriteKeys.isEmpty()) return emptyList()
        val where = StringBuilder("1 = 1")
        val args = ArrayList<String>()
        if (favoriteKeys != null) {
            // keys are 32 hex characters this app generated, written straight into the statement
            // so a long favourites list cannot hit SQLite's 999-parameter limit
            where.append(" AND d.key IN (")
                .append(favoriteKeys.filter { it.matches(Regex("[0-9a-f]{32}")) }.joinToString(",") { "'$it'" })
                .append(')')
        }
        val nq = Text.norm(q)
        if (nq.isEmpty()) {
            return query(d, "SELECT $DRUG_COLS FROM drugs d WHERE $where ORDER BY d.ar LIMIT $SEARCH_LIMIT", args)
        }
        val direct = searchSrch(d, where.toString(), args, nq)
        if (direct.size >= SEARCH_LIMIT) return direct
        // The index keeps a product's substance in Latin, so an Arabic substance name typed by the
        // user is translated back to the name the index carries and the same search runs again:
        // «باراسيتامول» then finds exactly what "paracetamol" finds, and a substance the CSV lists
        // under two names («فيتامين هـ|ألفا توكوفيرول») works through either word.
        val seen = direct.mapTo(HashSet()) { it.id }
        val merged = ArrayList<Drug>(direct)
        for (variant in arabicVariants(d, nq)) {
            if (merged.size >= SEARCH_LIMIT) break
            for (row in searchSrch(d, where.toString(), args, variant)) {
                if (merged.size >= SEARCH_LIMIT) break
                if (seen.add(row.id)) merged.add(row)
            }
        }
        return merged
    }

    /** The substance names an Arabic query stands for, as search-ready Latin text. */
    private fun arabicVariants(d: SQLiteDatabase, nq: String): List<String> {
        if (nq.none { it in '\u0600'..'\u06FF' }) return emptyList()
        val whole = ingredientNames(d, nq)
        if (whole.isNotEmpty()) return whole.flatMap { searchTerms(d, it) }
        val out = LinkedHashSet<String>()
        for (tok in nq.split(' ')) {
            if (tok.none { it in '\u0600'..'\u06FF' }) continue
            for (en in ingredientNames(d, tok)) {
                for (term in searchTerms(d, en)) out.add(Text.norm(nq.replaceFirst(tok, term)))
            }
        }
        return out.toList()
    }

    /**
     * The Latin search terms for one substance: its full name, and the molecule without its salt.
     * The index writes a substance the way each product's composition writes it ("PSEUDOEPHEDRINE
     * HCL", "METFORMIN", "SALBUTAMOL"), while the ingredient table carries one canonical name
     * ("PSEUDOEPHEDRINE HYDROCHLORIDE"). Searching only the canonical name found 0 of the 107
     * pseudoephedrine products, so the salt-free first word is searched too. Words that name a
     * salt or a carrier instead of a molecule are never used on their own: searching "sodium"
     * would return half the index.
     */
    private fun searchTerms(d: SQLiteDatabase, name: String): List<String> {
        val norm = Text.norm(name)
        if (norm.isEmpty()) return emptyList()
        val out = LinkedHashSet<String>()
        out.add(norm)
        val first = norm.substringBefore(' ')
        if (first.length >= 5 && first != norm && first !in SALTFREE_STOP) out.add(first)
        // the spellings the products themselves carry for this substance (ALBUTEROL SULFATE is
        // written SALBUTAMOL on every Egyptian pack), built from the index at release time
        try {
            d.rawQuery("SELECT term FROM ing_alias WHERE name = ? LIMIT 6", arrayOf(name)).use { c ->
                while (c.moveToNext()) {
                    val t = c.getString(0).orEmpty().trim()
                    if (t.isNotEmpty()) out.add(t)
                }
            }
        } catch (_: Exception) {
        }
        return out.toList()
    }

    /** Ingredient rows whose Arabic name contains the typed text, in the index's own spelling. */
    private fun ingredientNames(d: SQLiteDatabase, text: String): List<String> {
        val out = ArrayList<String>()
        try {
            d.rawQuery("SELECT name FROM ing WHERE ar_srch LIKE ? LIMIT 20", arrayOf("%$text%")).use { c ->
                while (c.moveToNext()) {
                    val n = c.getString(0).orEmpty().trim()
                    if (n.isNotEmpty() && !out.contains(n)) out.add(n)
                }
            }
        } catch (_: Exception) {
        }
        return out
    }

    /** One pass of the Latin search: prefix hits first, then every product carrying each word. */
    private fun searchSrch(d: SQLiteDatabase, where: String, base: List<String>, nq: String): List<Drug> {
        val args = ArrayList(base)
        val prefixArgs = ArrayList(args).apply { add(nq); add("$nq\uFFFF") }
        val starts = query(
            d,
            "SELECT $DRUG_COLS FROM drugs d WHERE $where AND d.srch COLLATE NOCASE >= ?"
                + " AND d.srch COLLATE NOCASE < ? ORDER BY d.ar LIMIT $SEARCH_LIMIT",
            prefixArgs,
        )
        if (starts.size >= SEARCH_LIMIT) return starts
        // Names that start with what was typed come first, then every product that carries each
        // word typed, in any order. One LIKE over the whole query was a lie: srch is
        // "<name> <substance> <company> <strength> ...", so a strength written after the name
        // ("omeprazole 20") had to sit in that exact spot. It matched nothing although 80
        // products carry both words, and the screen then said there was no such drug.
        val tokens = nq.split(' ').filter { it.isNotEmpty() }.take(6)
        val tokenClause = tokens.joinToString(" AND ") { "d.srch LIKE ?" }
        args.addAll(tokens.map { "%$it%" })
        args.add("$nq%")
        val all = query(
            d,
            "SELECT $DRUG_COLS FROM drugs d WHERE $where AND $tokenClause"
                + " ORDER BY CASE WHEN d.srch LIKE ? THEN 0 ELSE 1 END, d.ar LIMIT $SEARCH_LIMIT",
            args,
        )
        if (starts.isEmpty()) return all
        val seen = starts.mapTo(HashSet()) { it.id }
        val merged = ArrayList<Drug>(starts)
        for (row in all) {
            if (merged.size >= SEARCH_LIMIT) break
            if (seen.add(row.id)) merged.add(row)
        }
        return merged
    }

    fun byId(id: Long): Drug? =
        query(open(), "SELECT $DRUG_COLS FROM drugs d WHERE d.id = ?", listOf(id.toString())).firstOrNull()

    fun all(): List<Drug> = query(open(), "SELECT $DRUG_COLS FROM drugs d ORDER BY d.id", emptyList())

    fun count(): Int = open().rawQuery("SELECT count(*) FROM drugs", null).use { if (it.moveToNext()) it.getInt(0) else 0 }

    /**
     * A product the source does not cover answers with an empty Clinical. A read that fails
     * throws: a broken index must not be presented as "the EDA publishes nothing for this drug",
     * which is a medical statement, not an error message.
     */
    fun clinical(drugId: Long): Clinical {
        open().rawQuery(
            "SELECT uses_ar, uses_ar_short, con_ar, con_none FROM clinical WHERE drug_id = ?",
            arrayOf(drugId.toString()),
        ).use { c ->
            if (!c.moveToNext()) return Clinical()
            return Clinical(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getInt(3) != 0)
        }
    }

    /**
     * A product that carries a warning carries one line saying why: its substance was withdrawn
     * or restricted in other markets, or the product itself is cancelled or an illegal import.
     * The product stays in the index: he asked for the warning, not for the row to disappear.
     * Null means nothing is recorded, which is the normal answer for most products.
     */
    fun warning(drugId: Long): Warning? = try {
        open().rawQuery(
            "SELECT note, COALESCE(kind, 'withdrawn') FROM withdrawn WHERE drug_id = ?",
            arrayOf(drugId.toString()),
        ).use {
            if (!it.moveToNext()) return null
            val text = it.getString(0).orEmpty().trim()
            if (text.isEmpty()) null else Warning(text, it.getString(1).orEmpty().trim().ifEmpty { "withdrawn" })
        }
    } catch (_: Exception) {
        null
    }

    fun clinicalCount(): Int = try {
        open().rawQuery("SELECT count(*) FROM clinical", null).use { if (it.moveToNext()) it.getInt(0) else 0 }
    } catch (_: Exception) { 0 }

    /**
     * Uses of the product's active ingredients, in the order the product lists them. Three sources,
     * narrowest first: a line written for this product (drug_ing_use), then the reviewed substance
     * list (ing_use), then the cleaned label line (ing.ar_short). The product's own line comes first
     * because a substance can be used for different things in different products: the only
     * DIMETHICONE label line in the data is a diaper-rash cream, while Coloverin D is an
     * antiflatulent. A substance with no line from any source is skipped, never shown empty.
     *
     * Empty means nothing is known for this product - a normal answer, not a failure. A read that
     * fails throws, the same rule as [clinical]: a broken index must never be shown as "this
     * medicine has no uses".
     */
    fun ingredientUses(drugId: Long): List<IngredientUse> {
        val out = ArrayList<IngredientUse>()
        open().rawQuery(
            "SELECT di.name, iu.en, iu.ar, i.ar_short, i.ind_en, du.ar,"
                + " (du.drug_id IS NOT NULL) AS has_own FROM drug_ing di"
                + " LEFT JOIN drug_ing_use du ON du.drug_id = di.drug_id AND du.name = di.name"
                + " LEFT JOIN ing_use iu ON iu.name = di.name"
                + " LEFT JOIN ing i ON i.name = di.name"
                + " WHERE di.drug_id = ? ORDER BY di.pos",
            arrayOf(drugId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0).orEmpty()
                // a product-level line that is present but empty says this substance does not apply
                // to this product at all, so it is skipped instead of falling back to the generic
                // text: a diaper-rash cream's dimethicone has no business on an antiflatulent card
                val hasOwn = c.getInt(6) != 0
                if (hasOwn && c.getString(5).orEmpty().isBlank()) continue
                // this product's own line wins, then the reviewed list, then the cleaned label
                // line: all three are written for this card, so none is cut or cleaned here
                val ar = c.getString(5).orEmpty()
                    .ifBlank { c.getString(2).orEmpty() }
                    .ifBlank { c.getString(3).orEmpty() }
                if (ar.isBlank()) continue
                val en = c.getString(1).orEmpty().ifBlank { c.getString(4).orEmpty() }
                out.add(IngredientUse(name, en, ar))
            }
        }
        return out
    }

    fun ingredientUseCount(): Int = try {
        open().rawQuery("SELECT count(*) FROM ing_use", null).use { if (it.moveToNext()) it.getInt(0) else 0 }
    } catch (_: Exception) { 0 }

    fun ingredients(drugId: Long): List<Ingredient> {
        val out = ArrayList<Ingredient>()
        open().rawQuery(
            "SELECT i.disp, i.ind_en, i.ind_ar, i.con_en, i.con_ar FROM drug_ing di"
                + " JOIN ing i ON i.name = di.name WHERE di.drug_id = ? ORDER BY di.pos",
            arrayOf(drugId.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                out.add(Ingredient(c.getString(0).orEmpty(), c.getString(1).orEmpty(), c.getString(2).orEmpty(),
                    c.getString(3).orEmpty(), c.getString(4).orEmpty()))
            }
        }
        return out
    }

    private fun query(d: SQLiteDatabase, sql: String, args: List<String>): List<Drug> {
        val out = ArrayList<Drug>()
        val c: Cursor = d.rawQuery(sql, args.toTypedArray())
        c.use {
            while (it.moveToNext()) {
                out.add(
                    Drug(
                        id = it.getLong(0),
                        ar = it.getString(1).orEmpty().trim(),
                        en = it.getString(2).orEmpty().trim(),
                        sci = it.getString(3).orEmpty().trim(),
                        mfr = it.getString(4).orEmpty().trim(),
                        cls = it.getString(5).orEmpty().trim(),
                        route = it.getString(6).orEmpty().trim(),
                        price = it.getDouble(7).takeIf { p -> p > 0 && !p.isNaN() && !p.isInfinite() } ?: 0.0,
                        srch = it.getString(8).orEmpty().trim(),
                        key = it.getString(9).orEmpty().trim(),
                        warnKind = it.getString(10).orEmpty().trim(),
                    ),
                )
            }
        }
        return out
    }
}
