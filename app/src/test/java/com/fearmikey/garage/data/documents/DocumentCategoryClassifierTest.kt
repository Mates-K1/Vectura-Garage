package com.fearmikey.garage.data.documents

import com.fearmikey.garage.data.local.entity.CustomDocumentCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentCategoryClassifierTest {

    private fun assertCategory(expected: CustomDocumentCategory, text: String) =
        assertEquals(text, expected, DocumentCategoryClassifier.classify(text))

    @Test
    fun `registration road tax plates and tags`() {
        assertCategory(CustomDocumentCategory.REGISTRATION, "Registration renewal 2026")
        assertCategory(CustomDocumentCategory.REGISTRATION, "Road tax")
        assertCategory(CustomDocumentCategory.REGISTRATION, "License plates")
        assertCategory(CustomDocumentCategory.REGISTRATION, "Tags")
        assertCategory(CustomDocumentCategory.REGISTRATION, "DMV fee")
        assertCategory(CustomDocumentCategory.REGISTRATION, "Kfz-Steuer")
    }

    @Test
    fun `insurance policy premium`() {
        assertCategory(CustomDocumentCategory.INSURANCE, "Auto insurance")
        assertCategory(CustomDocumentCategory.INSURANCE, "Policy renewal")
        assertCategory(CustomDocumentCategory.INSURANCE, "6 month premium")
        assertCategory(CustomDocumentCategory.INSURANCE, "Kfz-Versicherung")
    }

    @Test
    fun `tax excise property tax`() {
        assertCategory(CustomDocumentCategory.TAX, "Excise")
        assertCategory(CustomDocumentCategory.TAX, "Personal property tax")
        assertCategory(CustomDocumentCategory.TAX, "Taxes")
    }

    @Test
    fun `fines citations tickets parking and toll violations`() {
        assertCategory(CustomDocumentCategory.FINE, "Speeding ticket")
        assertCategory(CustomDocumentCategory.FINE, "Parking citation")
        assertCategory(CustomDocumentCategory.FINE, "Toll violation")
        assertCategory(CustomDocumentCategory.FINE, "Fine")
    }

    @Test
    fun `roadside AAA towing`() {
        assertCategory(CustomDocumentCategory.ROADSIDE, "AAA membership")
        assertCategory(CustomDocumentCategory.ROADSIDE, "Roadside assistance")
        assertCategory(CustomDocumentCategory.ROADSIDE, "Towing plan")
    }

    @Test
    fun `nothing recognizable is Other`() {
        assertCategory(CustomDocumentCategory.OTHER, "Extended warranty")
        assertCategory(CustomDocumentCategory.OTHER, "")
        assertNull(DocumentCategoryClassifier.match("   "))
    }

    @Test
    fun `short keywords match whole words only`() {
        // "tag" in "postage", "fine" in "refined", "tow" in "towel", "aaa" in "baaad".
        assertCategory(CustomDocumentCategory.OTHER, "Postage")
        assertCategory(CustomDocumentCategory.OTHER, "Refined fuel note")
        assertCategory(CustomDocumentCategory.OTHER, "Towel")
    }

    @Test
    fun `notes are a fallback when the title says nothing`() {
        assertEquals(CustomDocumentCategory.INSURANCE, DocumentCategoryClassifier.classify("Annual", "insurance renewal"))
        assertEquals(CustomDocumentCategory.FINE, DocumentCategoryClassifier.classify("Speeding ticket", "insurance will go up"))
    }

    @Test
    fun `specific kinds win over generic tax words`() {
        assertCategory(CustomDocumentCategory.REGISTRATION, "Vehicle registration tax")
        assertCategory(CustomDocumentCategory.FINE, "Tax penalty")
    }
}
