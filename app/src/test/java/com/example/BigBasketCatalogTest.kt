package com.example

import com.example.data.sku.BigBasketCatalogLoader
import com.example.data.sku.SkuCategory
import com.example.data.sku.SkuSource
import com.example.domain.sku.BigBasketCatalogParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class BigBasketCatalogTest {

    private val header = "# comment\n"
    private fun row(sku: String, ean: String = "", mrp: String = "", zone: String = "Ambient") =
        listOf(sku, "Test Product", "Brand", "Company Ltd.", zone, "Snacks", "Single", "1", "200 g", "Veg", ean, mrp, "", "https://www.bigbasket.com/pd/$sku/x/")
            .joinToString("\t")

    @Test
    fun parsesFieldsAndOnlyKeepsValidEans() {
        val text = header + row("70000801", ean = "8904063231567", mrp = "60") + "\n" +
            row("70000802", ean = "1204020") + "\n" + row("20006647", zone = "Fresh F&V") + "\n"
        val r = BigBasketCatalogParser.parse(text, 1L)
        assertEquals(3, r.items.size)
        val a = r.items[0]
        assertEquals("Company Ltd.", a.company)
        assertEquals(SkuCategory.FMCG, a.category)
        assertEquals(SkuSource.CATALOG, a.source)
        assertEquals("Rs 60", a.mrp)
        assertEquals(listOf("8904063231567"), a.eanList())
        assertEquals("https://www.bigbasket.com/pd/70000801/x/", a.sourceUrl)
        assertTrue(r.items[1].eanList().isEmpty())
        assertEquals(1, r.invalidEanCount)
        assertEquals(SkuCategory.FRUIT_VEG, r.items[2].category)
    }

    @Test
    fun rejectsBadRowsAndDuplicates() {
        val r = BigBasketCatalogParser.parse(row("123abc") + "\n" + row("70000801") + "\n" + row("70000801") + "\nshort\tline", 1L)
        assertEquals(1, r.items.size)
        assertEquals(3, r.rejectedLines.size)
    }

    @Test
    fun bundledCatalogHas1348UniqueProducts() {
        val file = listOf("src/main/assets/bigbasket_catalog.tsv", "app/src/main/assets/bigbasket_catalog.tsv")
            .map(::File).first { it.exists() }
        val r = BigBasketCatalogParser.parse(file.readText(Charsets.UTF_8), 1L)
        assertEquals(emptyList<String>(), r.rejectedLines)
        assertEquals(1348, r.items.size)
        assertEquals(1348, r.items.map { it.sku }.toSet().size)
        assertEquals(51, r.items.mapNotNull { it.company }.toSet().size)
        assertEquals(53, r.items.count { it.category == SkuCategory.FRUIT_VEG })
        assertEquals(102, r.items.count { it.eanList().isNotEmpty() })
        assertTrue(r.items.all { it.productName.isNotBlank() })
    }

    @Test
    fun loaderAddsOnceAndLeavesExistingRowsAlone() = runBlocking {
        val store = FakeSkuStore()
        var loaded = false
        val text = row("70000801") + "\n" + row("70000802") + "\n"
        val loader = BigBasketCatalogLoader(store, { text }, { loaded }, { loaded = true })
        assertEquals(2, loader.ensureLoaded())
        assertEquals(0, loader.ensureLoaded())
        assertEquals(2, store.countBySource(SkuSource.CATALOG))
    }

    @Test
    fun brokenFileDoesNotThrow() = runBlocking {
        val loader = BigBasketCatalogLoader(FakeSkuStore(), { error("boom") }, { false }, {})
        assertEquals(0, loader.ensureLoaded())
    }
}
