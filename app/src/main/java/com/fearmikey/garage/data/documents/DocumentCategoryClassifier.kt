package com.fearmikey.garage.data.documents

import com.fearmikey.garage.data.local.entity.CustomDocumentCategory

/**
 * Picks a [CustomDocumentCategory] from free text (a LubeLogger tax record's description, plus its
 * notes as a fallback) by keyword (issue #126). Used for tax records pulled from LubeLogger that
 * don't carry the "Garage Category" extra field; a category the user picks is never re-guessed.
 *
 * Matching is case-insensitive. Keywords of up to four characters ("aaa", "dmv", "tag", "fine") must be a
 * whole word, so "tag" doesn't match "postage"; longer ones match anywhere, which also catches
 * plurals and compounds ("Kfz-Steuer"). The first matching keyword wins, so the specific kinds
 * (fines, roadside, insurance, registration) come before the generic tax words: "registration tax"
 * is a registration, "parking ticket" a fine.
 */
object DocumentCategoryClassifier {

    private val keywords: List<Pair<String, CustomDocumentCategory>> = buildList {
        fun add(category: CustomDocumentCategory, vararg words: String) = words.forEach { add(it to category) }

        add(
            CustomDocumentCategory.FINE,
            "fine", "fines", "citation", "ticket", "parking violation", "toll violation", "violation", "penalty",
            "speeding", "red light", "bußgeld", "strafzettel", "amende", "multa",
        )
        add(
            CustomDocumentCategory.ROADSIDE,
            "roadside", "aaa", "caa", "towing", "tow", "breakdown", "pannenhilfe", "adac",
        )
        add(
            CustomDocumentCategory.INSURANCE,
            "insurance", "insur", "policy", "premium", "liability", "collision", "comprehensive", "geico",
            "progressive", "state farm", "allstate", "versicherung", "assurance", "seguro", "assicurazione",
        )
        add(
            CustomDocumentCategory.REGISTRATION,
            "registration", "register", "road tax", "vehicle tax", "plate", "plates", "tag", "tags", "sticker",
            "renewal", "dmv", "bmv", "mvd", "rmv", "title", "zulassung", "kfz-steuer", "kfz steuer",
            "immatriculation", "matrícula", "bollo",
        )
        add(
            CustomDocumentCategory.TAX,
            "tax", "taxes", "excise", "property tax", "ad valorem", "steuer", "impôt", "impuesto",
        )
    }

    private val matchers: List<Pair<Regex, CustomDocumentCategory>> = keywords.map { (keyword, category) ->
        val escaped = Regex.escape(keyword)
        val pattern = if (keyword.length <= 4) "(?<!\\p{L})$escaped(?!\\p{L})" else escaped
        Regex(pattern, RegexOption.IGNORE_CASE) to category
    }

    /** The category of the first keyword found in [text], or null when none matches. */
    fun match(text: String?): CustomDocumentCategory? {
        val normalized = text?.trim()?.lowercase().orEmpty()
        if (normalized.isEmpty()) return null
        return matchers.firstOrNull { (regex, _) -> regex.containsMatchIn(normalized) }?.second
    }

    /** The category for a document called [title] (falling back to its [notes]); [CustomDocumentCategory.OTHER] if nothing matches. */
    fun classify(title: String?, notes: String? = null): CustomDocumentCategory =
        match(title) ?: match(notes) ?: CustomDocumentCategory.OTHER
}
