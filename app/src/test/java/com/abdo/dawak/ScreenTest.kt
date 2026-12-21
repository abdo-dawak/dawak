package com.abdo.dawak

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.abdo.dawak.crash.CrashActivity
import com.abdo.dawak.data.DawakRepository
import com.abdo.dawak.data.DrugIndex
import com.abdo.dawak.data.UserDatabase
import org.junit.Assert.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.util.concurrent.TimeUnit
import java.io.FileOutputStream

/**
 * Every screen drawn at the user's phone: a Poco C75 is 720x1640 pixels at density 2, so 360dp
 * wide. The shots are what he will see, not a scaled-up desktop rendering.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class ScreenTest {

    private val out = File("/tmp/dawak2-shots")
    private val w = 720
    private val h = 1640

    @Before
    fun setUp() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        listOf("dawak.db", "dawak.db.tmp", "user.db", "user.db-wal", "user.db-shm", "last_crash.txt").forEach {
            File(ctx.filesDir, it).delete()
        }
        // Room keeps its files in databases/, so the tests must wipe that too or a search history
        // written by one test would be on the next one's opening screen
        ctx.getDatabasePath("user.db").parentFile?.listFiles()?.forEach { it.delete() }
        ctx.getSharedPreferences("dawak", Context.MODE_PRIVATE).edit().clear().commit()
        UserDatabase.closeForTest()
        DrugIndex(ctx).closeForTest()
        out.mkdirs()
    }

    /** The repo the screens read: the history has to go through it, not a second Room instance. */
    private fun repo(): DawakRepository =
        (ApplicationProvider.getApplicationContext<Context>() as DawakApp).repo

    /** The searches he ran before, as the app itself would have recorded them, oldest first. */
    private fun seedHistory(vararg queries: String) {
        runBlocking { queries.forEach { repo().logSearch(it) } }
    }

    private fun clearHistory() {
        runBlocking { repo().clearSearchHistory() }
    }

    private fun open(route: String, name: String, query: String = ""): File {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(ctx, MainActivity::class.java).putExtra("route", route).putExtra("query", query)
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        // the screens read the index on a background thread: let those calls finish
        // the search waits for a 150 ms debounce, so the looper's clock has to move too, not just
        // drain: idling alone would draw the screen before the query ever ran
        repeat(40) {
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
            Thread.sleep(15)
        }
        val decor = controller.get().window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, w, h)
        repeat(4) { ShadowLooper.idleMainLooper() }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        val f = File(out, "$name.png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return f
    }

    @Test
    fun theSearchHistoryScreen() {
        seedHistory("باراسيتامول", "كونجستال", "فولتارين", "Augmentin", "بنادول")
        val f = open("home", "01_home_history")
        assertTrue("the history screen drew something", f.length() > 5_000)
    }

    @Test
    fun theEmptyHistoryScreen() {
        clearHistory()
        val f = open("home", "01_home_empty")
        assertTrue("the empty screen drew something", f.length() > 5_000)
    }

    @Test
    fun theClearedHistoryScreen() {
        seedHistory("باراسيتامول", "كونجستال")
        clearHistory()
        val f = open("home", "01c_home_cleared")
        assertTrue("the cleared screen drew something", f.length() > 5_000)
    }

    @Test
    fun theSearchResultsScreen() {
        val f = open("home", "01b_home_results", query = "باراسيتامول")
        assertTrue("the results screen drew something", f.length() > 5_000)
    }

    /** The safety net: what he sees instead of the app disappearing. */
    @Test
    fun theCrashScreen() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        File(ctx.filesDir, "last_crash.txt").writeText(
            """
            Dawak crash report
            When: 2026-12-20 21:40:02
            Version: 2.0 (3)
            Android: 15 (SDK 35)
            Device: Xiaomi 24116PCCAG
            Thread: main

            java.lang.IllegalStateException: Couldn't read row 12, col 3 from CursorWindow.
            	at com.abdo.dawak.data.DrugIndex.query(DrugIndex.kt:112)
            	at com.abdo.dawak.data.DrugIndex.search(DrugIndex.kt:126)
            	at com.abdo.dawak.data.DawakRepository.search(DawakRepository.kt:52)
            	at com.abdo.dawak.vm.HomeViewModel${'$'}init${'$'}1.invokeSuspend(HomeViewModel.kt:44)
            	at kotlinx.coroutines.DispatchedTask.run(DispatchedTask.kt:101)
            """.trimIndent(),
        )
        val controller = Robolectric.buildActivity(CrashActivity::class.java).setup()
        repeat(10) { ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS) }
        val decor = controller.get().window.decorView
        decor.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        decor.layout(0, 0, w, h)
        repeat(4) { ShadowLooper.idleMainLooper() }
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bmp))
        val f = File(out, "06_crash.png")
        FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue("the crash screen drew something", f.length() > 5_000)
    }

    /** Names that start with digits: the row and the detail title must read in the right order. */
    @Test
    fun theDigitNames() {
        open("home", "10_row_123", query = "1 2 3")
        open("detail:1", "11_detail_123")
        open("home", "12_row_5ht", query = "5-هت")
        open("detail:12", "13_detail_5ht")
        open("home", "14_row_999", query = "9999999999")
        open("detail:13", "15_detail_999")
        open("home", "16_row_arabic", query = "باراسيتامول-أدكو")
        open("detail:16879", "17_detail_arabic")
    }

    /** A product whose twelve ingredients carry uses: every one must be listed, none invented. */
    @Test
    fun theManyIngredientCard() {
        open("detail:16395", "20_orcinta")
        open("detail:1", "21_123")
        open("detail:689", "22_zinc")
        open("detail:2722", "23_menthol")
    }

    /** v10: Coloverin D and A, where the substance's generic line was the wrong use. */
    @Test
    fun theColoverinCards() {
        open("detail:4887", "29_coloverin_d")
        open("detail:4886", "30_coloverin_a")
    }

    /** v27: the accepted use corrections. */
    @Test
    fun theV27Uses() {
        open("detail:2812", "70_folic_v27")
        open("detail:6281", "71_dinoprostone_v27")
        open("detail:11846", "72_ketamine_v27")
    }

    /** v28: the strength search, the missing-uses line, the EDA card and the big card. */
    @Test
    fun theV28Cards() {
        open("home", "76_metformin_v28", query = "metformin 500")
        open("detail:14535", "77_motilium_v28")
        open("detail:16395", "78_orcinta_v28")
        open("detail:51", "79_eda_uses_v28")
        open("detail:24262", "80_voltaren_v28")
        open("detail:391", "81_one_line_v28")
        open("detail:9832", "82_vag_tablet_v28")
        open("detail:286", "83_solution_v28")
    }

    /** v29: one uses card only, the substance's, with the note back on every product. */
    @Test
    fun theV29OneUsesCard() {
        open("detail:51", "84_abimol_v29")
        open("detail:24262", "85_voltaren_v29")
        open("detail:14535", "86_motilium_v29")
    }

    /** v30: the one-line note under the uses title. */
    @Test
    fun theV30ShortNote() {
        open("detail:51", "87_abimol_v30")
    }

    /** v31: the common substances, one plain line each. */
    @Test
    fun theV31CommonLines() {
        open("detail:51", "88_abimol_v31")
        open("detail:595", "89_metformin_v31")
        open("detail:3212", "90_brufen_v31")
    }

    /** v32: the first uses-audit batch on the card. */
    @Test
    fun theV32AuditBatch() {
        open("detail:726", "91_vitd_v32")
        open("detail:51", "92_abimol_v32")
    }

    /** v34: round two of the audit: the disputed lines and the override corrections. */
    @Test
    fun theV34RoundTwo() {
        open("detail:491", "93_albendazole_v34")
        open("detail:11328", "94_ivermectin_v34")
    }

    /** v35: the products that had no card at all and now have one. */
    @Test
    fun theV35NewIngredients() {
        open("detail:14535", "95_motilium_v35")
        open("detail:1313", "96_antinal_v35")
    }

    /** v40: the products the map linked to their one substance. */
    @Test
    fun theV40MappedProducts() {
        open("detail:4", "97_mapped_v40")
        open("detail:6", "98_mapped_v40")
    }

    /** v43: a normal card and a withdrawn one, side by side. */
    @Test
    fun theV43Withdrawn() {
        open("detail:51", "99_normal_v43")
        open("detail:125", "100_withdrawn_v43")
    }

    /** v45: the review round on the final build: normal, withdrawn, duplicate name, new substance, search. */
    @Test
    fun theV45Review() {
        open("detail:51", "101_normal_v45")
        open("detail:125", "102_withdrawn_v45")
        open("detail:9882", "103_dup_a_v45")
        open("detail:9883", "104_dup_b_v45")
        open("detail:6", "105_new_ing_v45")
        open("home", "106_search_v45", query = "دوريسيف")
    }

    /** v25: the dosage-form labels. */
    @Test
    fun theV26Forms() {
        open("detail:17364", "68_amphotericin_v26")
        open("detail:1", "69_tablets_v26")
    }

    /** v24: the plain "مضاد للفطريات" wording. */
    @Test
    fun theV24PlainWording() {
        open("detail:8888", "64_fungican_v24")
        open("detail:17364", "65_amphotericin_v24")
    }

    /** v23: organism names replaced with the plain class of medicine. */
    @Test
    fun theV23NoOrganismNames() {
        open("detail:8888", "61_fungican_v23")
        open("detail:17364", "62_amphotericin_v23")
        open("detail:1989", "63_averozolid_v23")
    }

    /** v16: the common-name terms, and the form still read from the name. */
    @Test
    fun theV16Terms() {
        open("detail:15489", "44_nizapex_v16")
        open("detail:69", "45_acapril_v16")
        open("detail:680", "46_alkasilon_v16")
    }

    /** v15: the form read from the name: a shampoo, a cream, tablets. */
    @Test
    fun theV15Forms() {
        open("detail:15489", "41_nizapex_v15")
        open("detail:1", "42_123_v15")
        open("detail:17", "43_cream_v15")
    }

    /** v14: the product that had nothing, and the one whose line was wrong. */
    @Test
    fun theV14Cards() {
        open("detail:1165", "39_andomilast_v14")
        open("detail:4887", "40_coloverin_d_v14")
    }

    /** v13: the rewritten Arabic, on the three cards he asked to see. */
    @Test
    fun theRewrittenArabic() {
        open("detail:4887", "35_coloverin_d_v13")
        open("detail:1165", "36_no_uses_v13")
        open("detail:562", "37_amoxicillin_v13")
        open("detail:1", "38_123_v13")
    }

    /** v12: one uses card only, and a product that has none at all. */
    @Test
    fun theCardsWithOneUsesCard() {
        open("detail:4887", "33_coloverin_d_v12")
        open("detail:1165", "34_no_uses")
    }

    /** v11: the card with no note above it, and a product whose substance was dropped. */
    @Test
    fun theCardsAfterTheNoteWent() {
        open("detail:4887", "31_coloverin_d_v11")
        open("detail:670", "32_dropped_substance")
    }

    /** v10: the 34 lines Claude's review corrected, on the two cards he asked to see. */
    @Test
    fun theCorrectedCards() {
        open("detail:1", "27_123_v10")
        open("detail:2511", "28_honey")
    }

    /** v9: the same cards after every bracketed gloss came out of the uses text. */
    @Test
    fun theCardsWithoutBrackets() {
        open("detail:1", "24_123_v9")
        open("detail:562", "25_amoxicillin")
        open("detail:1630", "26_aspirin")
    }

    /** The two phrasings reworded: prevention for folic acid, what the drug does for dinoprostone. */
    @Test
    fun theRewordedCards() {
        open("detail:229", "18_folic")
        open("detail:6281", "19_dinoprostone")
    }

    /** The three states of the uses area, for a reviewer to compare side by side. */
    @Test
    fun theWhoIngredientCard() {
        // 1: "1 2 3" paracetamol, no EDA text, one ingredient, WHO text present
        val f = open("detail:1", "07_who_card")
        assertTrue("the WHO card drew something", f.length() > 5_000)
    }

    @Test
    fun theEdaCard() {
        // 15150 carries the approved EDA text
        val f = open("detail:15150", "08_eda_card")
        assertTrue("the EDA card drew something", f.length() > 5_000)
    }

    @Test
    fun theNoUsesCard() {
        // 7: no EDA text and no ingredient in the international list: nothing to show
        val f = open("detail:7", "09_no_card")
        assertTrue("the no-card screen drew something", f.length() > 5_000)
    }

    @Test
    fun theDetailScreen() {
        // 15150: the approved text carries "(Not for under 16 years of age)"
        val f = open("detail:15150", "02_detail")
        assertTrue("the detail screen drew something", f.length() > 5_000)
    }

    @Test
    fun theDetailScreenWithTheLongestCompanyName() {
        // 7168: a 144-character manufacturer, the worst case in the index
        val f = open("detail:7168", "05_detail_long_company")
        assertTrue("the long-company detail drew something", f.length() > 5_000)
    }

    @Test
    fun theSettingsScreen() {
        val f = open("settings", "03_settings")
        assertTrue("the settings screen drew something", f.length() > 5_000)
    }

    @Test
    fun thePrivacyScreen() {
        val f = open("privacy", "04_privacy")
        assertTrue("the privacy screen drew something", f.length() > 5_000)
    }

    /** v45: two products whose substance line is new in this batch (abatacept, abemaciclib). */
    @Test
    fun theV45NewIngredients() {
        open("detail:16401", "99_orencia_v45")
        open("detail:23767", "99b_verzenio_v45")
    }

    /** v45 final: one product per dosage form, all six shapes the index carries. */
    @Test
    fun theV45Forms() {
        open("detail:1849", "a1_tablet_augmentin")
        open("detail:1016", "a2_capsule_amoxil")
        open("detail:4963", "a3_syrup_congestal")
        open("detail:3968", "a4_vial_ceftriaxone")
        open("detail:8856", "a5_cream_fucicort")
        open("detail:256", "a6_drops_acular")
    }

    /** Ketolac, both shapes, as the user asked for them by name. */
    @Test
    fun theKetolacPair() {
        open("detail:11867", "b1_ketolac_tabs")
        open("detail:11868", "b2_ketolac_amps")
    }

    /** v47: zero price, a restriction abroad, a cancelled product, an illegal import, a withdrawal. */
    @Test
    fun theV47Warnings() {
        open("detail:32", "c1_zero_price")
        open("detail:1113", "c2_restricted_analgin")
        open("detail:55", "c3_cancelled_abivit")
        open("detail:12", "c4_illegal_5ht")
        open("detail:125", "c5_withdrawn_acilighty")
    }

    /** v48: the Arabic substance names in the search box. */
    @Test
    fun theV48ArabicSearch() {
        open("home", "d1_paracetamol_ar", query = "باراسيتامول")
        open("home", "d2_omeprazole_ar", query = "أوميبرازول")
        open("home", "d3_paracetamol_en", query = "paracetamol")
        open("home", "d4_omeprazole_en", query = "omeprazole")
    }

    /** v49: the Arabic substance names the index spells differently, and the list marker. */
    @Test
    fun theV49ArabicSearch() {
        open("home", "e1_pseudo_ar", query = "سودوإيفيدرين")
        open("home", "e2_metformin_ar", query = "ميتفورمين")
        open("home", "e3_pseudo_en", query = "pseudoephedrine")
        open("home", "e4_metformin_en", query = "metformin")
        open("home", "e5_list_warn", query = "BUSCOPAN")
    }
}
