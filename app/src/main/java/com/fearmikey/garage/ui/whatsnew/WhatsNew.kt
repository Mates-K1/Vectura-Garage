package com.fearmikey.garage.ui.whatsnew

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.EventRepeat
import androidx.compose.material.icons.filled.LocalGasStation
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.ui.graphics.vector.ImageVector
import com.fearmikey.garage.R

/** One headline in the "What's new" dialog. */
data class WhatsNewItem(
    val icon: ImageVector,
    @param:StringRes val title: Int,
    @param:StringRes val description: Int,
)

/** The curated headlines for one release, keyed by its versionName (e.g. "1.6.0"). */
data class WhatsNewEntry(
    val versionName: String,
    val items: List<WhatsNewItem>,
) {
    /** Full release notes: the GitHub release for this version's tag. */
    val releaseNotesUrl: String
        get() = "https://github.com/fearmikey/Vectura-Garage/releases/tag/v$versionName"
}

/**
 * What one "What's new" popup shows: [shown] (newest first, at most [WhatsNew.MAX_VERSIONS_SHOWN]
 * versions) plus the names of [earlier] skipped versions, which only get a pointer to "See all changes".
 */
data class WhatsNewUpdate(
    val shown: List<WhatsNewEntry>,
    val earlier: List<String> = emptyList(),
) {
    init {
        require(shown.isNotEmpty()) { "a What's new popup needs at least one entry" }
    }

    /** One version: its GitHub release. Several: the releases list, which has all of them. */
    val seeAllUrl: String
        get() = if (shown.size == 1 && earlier.isEmpty()) shown.single().releaseNotesUrl else WhatsNew.RELEASES_URL
}

/**
 * Curated "What's new" entries, shown once after an update (see [WhatsNewPolicy]). Users who
 * skipped versions see every entry newer than the version they last opened, newest first, capped
 * at [MAX_VERSIONS_SHOWN] versions.
 *
 * Every release needs an entry here or must be listed in [silent]: WhatsNewEntriesTest and
 * scripts/build-release.sh refuse a release without one. Generate it from the CHANGELOG with
 * `scripts/whatsnew_from_changelog.py X.Y.Z` (AGENTS.md, RELEASE WORKFLOW). The script rewrites the
 * block between `// whatsnew:begin X.Y.Z` and `// whatsnew:end X.Y.Z` plus the matching block in
 * every strings_whatsnew.xml, so keep the markers and keep the list newest first.
 */
object WhatsNew {

    /** GitHub releases list, for "See all changes" when the popup covers several versions. */
    const val RELEASES_URL = "https://github.com/fearmikey/Vectura-Garage/releases"

    /** A popup lists at most this many versions; older skipped ones are only named. */
    const val MAX_VERSIONS_SHOWN = 2

    val entries: List<WhatsNewEntry> = listOf(
        // whatsnew:begin 1.7.0
        WhatsNewEntry(
            versionName = "1.7.0",
            items = listOf(
                WhatsNewItem(Icons.Filled.EditNote, R.string.whats_new_170_notes_title, R.string.whats_new_170_notes_desc),
                WhatsNewItem(Icons.Filled.Build, R.string.whats_new_170_part_title, R.string.whats_new_170_part_desc),
                WhatsNewItem(Icons.Filled.Tune, R.string.whats_new_170_quickadd_title, R.string.whats_new_170_quickadd_desc),
                WhatsNewItem(Icons.Filled.Speed, R.string.whats_new_170_odometer_title, R.string.whats_new_170_odometer_desc),
            ),
        ),
        // whatsnew:end 1.7.0
        // whatsnew:begin 1.6.1
        WhatsNewEntry(
            versionName = "1.6.1",
            items = listOf(
                WhatsNewItem(Icons.Filled.QrCodeScanner, R.string.whats_new_161_scan_title, R.string.whats_new_161_scan_desc),
                WhatsNewItem(Icons.Filled.BugReport, R.string.whats_new_161_crash_title, R.string.whats_new_161_crash_desc),
                WhatsNewItem(Icons.Filled.AttachMoney, R.string.whats_new_161_money_title, R.string.whats_new_161_money_desc),
                WhatsNewItem(Icons.Filled.Celebration, R.string.whats_new_161_whats_title, R.string.whats_new_161_whats_desc),
            ),
        ),
        // whatsnew:end 1.6.1
        // whatsnew:begin 1.6.0
        WhatsNewEntry(
            versionName = "1.6.0",
            items = listOf(
                WhatsNewItem(Icons.Filled.AutoAwesome, R.string.whats_new_160_name_title, R.string.whats_new_160_name_desc),
                WhatsNewItem(Icons.Filled.CloudSync, R.string.whats_new_160_server_title, R.string.whats_new_160_server_desc),
                WhatsNewItem(Icons.Filled.Widgets, R.string.whats_new_160_widgets_title, R.string.whats_new_160_widgets_desc),
                WhatsNewItem(Icons.Filled.LocalGasStation, R.string.whats_new_160_missed_title, R.string.whats_new_160_missed_desc),
                WhatsNewItem(Icons.Filled.PictureAsPdf, R.string.whats_new_160_pdf_title, R.string.whats_new_160_pdf_desc),
                WhatsNewItem(Icons.Filled.EventRepeat, R.string.whats_new_160_costs_title, R.string.whats_new_160_costs_desc),
            ),
        ),
        // whatsnew:end 1.6.0
    )

    /**
     * Releases that deliberately ship without a popup (e.g. a fix-only patch release), one quoted
     * versionName per line. Listing a version satisfies the release guard; users updating to it see
     * nothing new, and a skipped version with an entry still shows on the next update that has one.
     */
    val silent: Set<String> = setOf(
        // whatsnew:silent (scripts/whatsnew_from_changelog.py X.Y.Z --silent adds lines here)
    )

    /** The entry for [versionName], ignoring any suffix such as "-debug" or " (beta)". */
    fun entryFor(versionName: String): WhatsNewEntry? {
        val bare = bare(versionName)
        return entries.firstOrNull { it.versionName == bare }
    }

    /** Whether [versionName] (suffixes ignored) is listed in [silent]. */
    fun isSilent(versionName: String): Boolean = bare(versionName) in silent

    /**
     * Every entry newer than [lastSeenVersionName] and not newer than [currentVersionName], newest
     * first. Without a last-seen name (an update from a version that didn't record one) only the
     * current version's own entry counts.
     */
    fun entriesSince(
        lastSeenVersionName: String?,
        currentVersionName: String,
        entries: List<WhatsNewEntry> = this.entries,
    ): List<WhatsNewEntry> {
        val current = parseVersion(currentVersionName) ?: return emptyList()
        val lastSeen = lastSeenVersionName?.let(::parseVersion)
            ?: return listOfNotNull(entries.firstOrNull { it.versionName == bare(currentVersionName) })
        return entries
            .mapNotNull { entry -> parseVersion(entry.versionName)?.let { entry to it } }
            .filter { (_, version) -> compareVersions(version, lastSeen) > 0 && compareVersions(version, current) <= 0 }
            .sortedWith { a, b -> compareVersions(b.second, a.second) }
            .map { it.first }
    }

    /** [entriesSince], capped at [maxVersions] for the popup; `null` when there is nothing to show. */
    fun updateSince(
        lastSeenVersionName: String?,
        currentVersionName: String,
        maxVersions: Int = MAX_VERSIONS_SHOWN,
        entries: List<WhatsNewEntry> = this.entries,
    ): WhatsNewUpdate? {
        val all = entriesSince(lastSeenVersionName, currentVersionName, entries)
        if (all.isEmpty()) return null
        return WhatsNewUpdate(
            shown = all.take(maxVersions),
            earlier = all.drop(maxVersions).map { it.versionName },
        )
    }

    /**
     * The newest entry for [versionName] or an older version, for Settings: a release without its
     * own entry still lets the user reopen the last one.
     */
    fun latestUpTo(versionName: String): WhatsNewEntry? {
        val current = parseVersion(versionName) ?: return null
        return entries
            .mapNotNull { entry -> parseVersion(entry.versionName)?.let { entry to it } }
            .filter { (_, version) -> compareVersions(version, current) <= 0 }
            .maxWithOrNull { a, b -> compareVersions(a.second, b.second) }
            ?.first
    }

    private fun bare(versionName: String) = versionName.trim().substringBefore('-').substringBefore(' ')

    private fun parseVersion(versionName: String): List<Int>? =
        bare(versionName).split('.').map { it.toIntOrNull() ?: return null }

    /** Numeric comparison of dotted versions ("1.10.0" > "1.6.0"); `null` if either isn't one. */
    internal fun compareVersions(a: String, b: String): Int? {
        val pa = parseVersion(a) ?: return null
        val pb = parseVersion(b) ?: return null
        return compareVersions(pa, pb)
    }

    private fun compareVersions(a: List<Int>, b: List<Int>): Int {
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 }.compareTo(b.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }
}
