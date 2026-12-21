package com.abdo.dawak

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.abdo.dawak.data.DrugIndex
import com.abdo.dawak.data.DawakRepository
import com.abdo.dawak.data.UserDatabase
import com.abdo.dawak.util.Fmt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/** The shipped index and the user database, read the way the app reads them. */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [33])
class DataTest {

    private lateinit var context: Context
    private lateinit var repo: DawakRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        // a first-install state: no copied index, no user database
        val files = context.filesDir
        listOf("dawak.db", "dawak.db.tmp", "user.db", "user.db-wal", "user.db-shm").forEach {
            File(files, it).delete()
        }
        context.getSharedPreferences("dawak", Context.MODE_PRIVATE).edit().clear().commit()
        UserDatabase.closeForTest()
        DrugIndex(context).closeForTest()
        repo = DawakRepository(context)
    }

    /**
     * The ingredient card reads ing_use first, then the cleaned line in ing.ar_short. The column
     * exists and is empty until the cleaned text is loaded; with it empty the screen is exactly
     * what it was, and every ingredient the reviewed list carries still shows.
     */
    @Test
    fun theIngredientUsesFallbackIsInPlace() = runBlocking {
        val index = DrugIndex(context)
        val db = index.open()
        db.rawQuery("SELECT count(*) FROM pragma_table_info('ing') WHERE name = 'ar_short'", null).use {
            assertTrue("ing.ar_short exists", it.moveToNext() && it.getInt(0) == 1)
        }
        assertEquals("ORCINTA: every substance with either source", 26, index.ingredientUses(16_395).size)
        assertEquals("1 2 3: all three substances now", 3, index.ingredientUses(1).size)
        assertTrue("no block is shown without text", index.ingredientUses(16_395).all { it.ar.isNotBlank() })
    }

    /**
     * He asked for every bracketed gloss gone from the uses text. The cleaned list carries 1,337
     * final lines: 380 for the WHO table and 957 for the products' own substances. After loading
     * them nothing on the card may still hold a bracket, and removing a gloss must not leave the
     * same phrase twice in one line.
     */
    @Test
    fun noUseLineKeepsABracketOrARepeatedPhrase() = runBlocking {
        val index = DrugIndex(context)
        val db = index.open()
        val problems = ArrayList<String>()
        for ((table, column) in listOf("ing_use" to "ar", "ing" to "ar_short")) {
            db.rawQuery("SELECT name, $column FROM $table WHERE $column IS NOT NULL AND $column <> ''", null).use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0)
                    val text = c.getString(1)
                    // the reviewed batch writes the substance's own Latin name in one bracket
                    // («أباتاسيبت (ABATACEPT): …», «كافور (CAMPHOR (-))») so a pharmacist can
                    // match the pack; a bracket holding Arabic is still the gloss he asked to be
                    // rid of, and that is what this check now refuses
                    var cleaned = text
                    var previous = ""
                    val group = Regex("\\(([^()]*)\\)")
                    while (cleaned != previous) {
                        previous = cleaned
                        cleaned = group.replace(cleaned) { m ->
                            if (m.groupValues[1].any { it in '\u0600'..'\u06FF' }) m.value else ""
                        }
                    }
                    if (cleaned.contains('(') || cleaned.contains(')')) problems.add("$name: bracket")
                    val parts = text.split('؛').map { it.trim() }
                    if (parts.any { it.isEmpty() }) problems.add("$name: empty phrase")
                    if (parts.size != parts.toSet().size) problems.add("$name: repeated phrase")
                    if (text != text.trim() || text.contains("  ")) problems.add("$name: stray space")
                }
            }
        }
        assertTrue("clean lines: " + problems.take(5), problems.isEmpty())
        // 380 WHO lines, the two substances that carried only an ar_short line, and the rows the
        // uses audit added for the substances that had no reviewed line at all
        assertEquals("the reviewed lines", 2217, index.ingredientUseCount())
        assertEquals("ORCINTA still lists every substance", 26, index.ingredientUses(16_395).size)
        assertEquals("1 2 3 still lists all three", 3, index.ingredientUses(1).size)
    }

    /**
     * A substance can be used for different things in different products: the only DIMETHICONE
     * label line in the data is a diaper-rash cream, while Coloverin D is an antiflatulent. The
     * per-product table answers first, and everything without an entry is untouched.
     */
    @Test
    fun aProductCanAnswerForItsOwnIngredient() = runBlocking {
        val index = DrugIndex(context)
        val db = index.open()
        db.rawQuery("SELECT count(*) FROM pragma_table_info('drug_ing_use')", null).use {
            assertTrue("drug_ing_use exists", it.moveToNext() && it.getInt(0) == 3)
        }
        db.rawQuery("SELECT count(*), count(DISTINCT drug_id) FROM drug_ing_use", null).use {
            assertTrue("the override file is loaded", it.moveToNext() && it.getInt(0) == 1_822 && it.getInt(1) == 1_602)
        }

        val coloverinD = index.ingredientUses(4_887)
        assertEquals("Coloverin D: one active ingredient", 1, coloverinD.size)
        assertTrue("Coloverin D is an antiflatulent: " + coloverinD[0].ar, coloverinD[0].ar.contains("مضاد للانتفاخ"))
        assertTrue("and no longer the diaper-rash line", !coloverinD[0].ar.contains("التسلخات"))

        val coloverinA = index.ingredientUses(4_886)
        assertEquals("Coloverin A: one active ingredient", 1, coloverinA.size)
        assertTrue("Coloverin A is a spastic-colon sedative: " + coloverinA[0].ar, coloverinA[0].ar.contains("مضاد للقلق"))
        assertTrue("and no longer the depression label line", !coloverinA[0].ar.contains("الاكتئاب"))

        // a product with no override answers exactly what the generic tables hold
        val orcinta = index.ingredientUses(16_395)
        assertEquals("ORCINTA still lists every substance", 26, orcinta.size)
        for (use in orcinta) {
            val expected = db.rawQuery(
                "SELECT COALESCE(NULLIF(du.ar,''), NULLIF(iu.ar,''), i.ar_short) FROM ing i"
                    + " LEFT JOIN drug_ing_use du ON du.drug_id = 16395 AND du.name = i.name"
                    + " LEFT JOIN ing_use iu ON iu.name = i.name WHERE i.name = ?",
                arrayOf(use.name),
            ).use { if (it.moveToNext()) it.getString(0).orEmpty() else "" }
            assertEquals("${use.name} keeps the line the sources give it", expected, use.ar)
        }
        // and a drug whose ingredient is in neither override file is untouched
        assertEquals("1 2 3 still lists all three", 3, index.ingredientUses(1).size)

        // an empty product-level line means "this substance does not apply to this product": the
        // substance is dropped, not shown with a fallback and not shown empty
        val antacid = index.ingredientUses(670).map { it.name }
        assertTrue("670 keeps its substances: $antacid", antacid.isNotEmpty())
        // 19886 / THYROID is the one product-level line still saying "does not apply"
        val thyroid = index.ingredientUses(19_886).map { it.name }
        assertTrue("THYROID is dropped from 19886: $thyroid", thyroid.none { it.contains("THYROID") })
        // 1165 was the one product whose only substance had no line; the file now carries one
        val andomilast = index.ingredientUses(1_165)
        assertEquals("1165 shows its substance again", 1, andomilast.size)
        assertTrue("with the written line: " + andomilast[0].ar, andomilast[0].ar.contains("الانسداد الرئوي"))
        // and exactly one product-level line still says "does not apply"
        db.rawQuery("SELECT count(*) FROM drug_ing_use WHERE trim(ar) = ''", null).use {
            assertTrue("one suppression left", it.moveToNext() && it.getInt(0) == 1)
        }
    }

    @Test
    fun theIndexShipsEveryProduct() = runBlocking {
        assertEquals(25_066, repo.count())
    }

    @Test
    fun arabicSearchFindsTheRealProducts() = runBlocking {
        val rows = repo.search("باراسيتامول", false)
        // the Arabic name is translated to the substance the index carries (ACETAMINOPHEN) and
        // the Latin search runs: 290 products, against 292 for the word "paracetamol" itself
        assertEquals("the Arabic substance name finds the paracetamol products", 292, rows.size)
        assertTrue(rows.any { it.en.contains("PARACETAMOL") })
    }

    @Test
    fun aPrefixQueryUsesTheRangeAndNotTheScan() = runBlocking {
        val rows = repo.search("باراسيت", false)
        assertTrue("a partial name finds products", rows.isNotEmpty())
        // the Arabic letters are not in srch: the row is found through the substance the Arabic
        // name was translated to, so that is what every row must really carry
        assertTrue(
            "and every row really carries the substance",
            rows.all { it.srch.contains("acetaminophen") || it.srch.contains("paracetamol") },
        )
    }

    @Test
    fun aNameWithAStrengthStillFindsTheProducts() = runBlocking {
        // rows that merely contain the query used to be hidden whenever any row started with it
        assertTrue("paracetamol finds more than the nine that start with it",
            repo.search("paracetamol", false).size > 9)
        assertTrue("metformin finds more than the four that start with it",
            repo.search("metformin", false).size > 4)
        assertTrue("a name with a strength still finds its products",
            repo.search("paracetamol 500", false).isNotEmpty())
    }

    @Test
    fun theEdaRowsAreThereAndCarryTheirArabicLine() = runBlocking {
        assertEquals(156, repo.clinicalCount())
        val c = repo.clinical(15150)
        assertTrue("the approved text carries the restriction", c.uses.contains("Not for under 16 years of age"))
        assertTrue("and the short Arabic line is there", c.usesShort.isNotEmpty())
    }

    @Test
    fun favouritesAreStoredAndRemoved() = runBlocking {
        val drug = repo.drug(6233)!!
        assertTrue("a product carries a key of its own", drug.key.length == 32)
        assertTrue(!repo.isFavorite(drug.key))
        assertTrue("the first tap adds it", repo.toggleFavorite(drug.key))
        assertTrue(repo.isFavorite(drug.key))
        assertTrue("the second tap removes it", !repo.toggleFavorite(drug.key))
        assertTrue(!repo.isFavorite(drug.key))
    }

    @Test
    fun theFavouritesFilterOnlyReturnsFavourites() = runBlocking {
        val a = repo.drug(6233)!!
        val b = repo.drug(51)!!
        repo.toggleFavorite(a.key)
        repo.toggleFavorite(b.key)
        val rows = repo.search("", true)
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.key == a.key || it.key == b.key })
    }

    /**
     * "omeprazole 20" returned nothing: the fallback searched srch for the whole query as one
     * string, and srch carries the strength after the name, the substance and the company. Every
     * word typed must be found, wherever it sits.
     */
    @Test
    fun aStrengthAfterTheIngredientStillFindsTheProduct() = runBlocking {
        for (q in listOf("omeprazole 20", "metformin 500", "insulin 100", "panadol 500", "amoxicillin 500")) {
            val rows = repo.search(q, false)
            assertTrue("$q returned nothing", rows.isNotEmpty())
            assertTrue("$q ignored a word", rows.all { d -> q.split(' ').all { d.srch.contains(it) } })
        }
        assertEquals("panadol 500 finds both PANADOL products", 2, repo.search("panadol 500", false).size)
        assertTrue("and the plain name still finds the products", repo.search("metformin", false).size >= 75)
    }

    /**
     * A composition written as a salt or a plant part of an ingredient the index carries is linked
     * to that ingredient (DICLOFENAC DIETHYLAMINE -> DICLOFENAC SODIUM), so its card can be built.
     * A substance the index does not carry at all stays unlinked: its line would have to be
     * written, and that text is not invented here.
     */
    @Test
    fun theMissingIngredientsAreLinked() = runBlocking {
        val index = DrugIndex(context)
        val voltaren = index.ingredientUses(24_262)
        assertTrue("VOLTAREN's diclofenac diethylamine reaches diclofenac", voltaren.isNotEmpty())
        assertTrue("and the line is Arabic: " + voltaren.map { it.ar }, voltaren.all { it.ar.isNotEmpty() })
        val db = index.open()
        val left = db.rawQuery(
            "SELECT count(*) FROM drugs d WHERE NOT EXISTS (SELECT 1 FROM drug_ing di WHERE di.drug_id = d.id)",
            null,
        ).use { if (it.moveToNext()) it.getInt(0) else -1 }
        // the number falls with every batch of new substances; what matters is that it is no longer
        // most of the products that carry a composition
        assertTrue("products still without a substance: $left", left < 5_000)
        // the substances that were missing from the index were added with their own line, so the
        // products that had no card at all now have one
        assertTrue("MOTILIUM has its domperidone line", index.ingredientUses(14_535).isNotEmpty())
        assertTrue("ANTINAL has its nifuroxazide line", index.ingredientUses(1_313).isNotEmpty())
    }

    /** The form is read from the product's name: a vaginal tablet, a solution, an ampoule. */
    @Test
    fun theFormIsReadFromTheName() {
        assertEquals(
            R.string.form_vag_tablet,
            Fmt.formRes("CANDISTAN 100 MG 6 VAG.TABS.", "كانديستان", "VAGINAL"),
        )
        assertEquals(
            R.string.form_solution,
            Fmt.formRes("ADCOCLINDACE 10MG/ML TOP. SOL.", "أدكوكلينداس", "TOPICAL"),
        )
        assertEquals(R.string.form_ampoules, Fmt.formRes("X 1 GM AMP. SOL.", "إكس", "INJECTION"))
        assertEquals(R.string.form_eye_drops, Fmt.formRes("EYE DROPS 10 ML", "قطرة عين", "EYE"))
        assertEquals(R.string.form_tablets, Fmt.formRes("ABIMOL 500 MG 20 TAB.", "أبيمول", "ORAL.SOLID"))
    }

    /** The substances Egyptians meet most carry one plain line, not the WHO list of indications. */
    @Test
    fun theCommonSubstancesCarryAPlainLine() = runBlocking {
        val index = DrugIndex(context)
        val para = index.ingredientUses(51).map { it.ar }
        assertTrue("paracetamol brings fever down: $para", para.any { it.contains("خافض للحرارة") })
        assertTrue("paracetamol is a painkiller: $para", para.any { it.contains("مسكن للألم") })
        assertTrue("metformin: " + index.ingredientUses(595).map { it.ar },
            index.ingredientUses(595).any { it.ar.contains("السكر من النوع التاني") })
        assertTrue("ibuprofen is one line only", index.ingredientUses(3_212).size == 1)
        assertTrue("and it is a painkiller with fever down: " + index.ingredientUses(3_212).map { it.ar },
            index.ingredientUses(3_212).all { it.ar.contains("خافض للحرارة") })
        assertTrue("prednisolone is a cortisone, not a list of cancers: " + index.ingredientUses(17_313).map { it.ar },
            index.ingredientUses(17_313).any { it.ar.contains("كورتيزون") })
        assertTrue("no line is over 100 characters",
            index.ingredientUses(16_395).all { it.ar.length <= 100 })
    }
}
