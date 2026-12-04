package org.qosp.notes.ui.search

import org.qosp.notes.R
import org.qosp.notes.data.model.Note
import org.qosp.notes.data.model.Notebook

enum class FilterMode {
    ALLOW,
    INCLUDE,
    REQUIRE,
    EXCLUDE,
}

enum class NoteTypeFilter(val label: Int) {
    LIST(R.string.search_filter_type_list),
    NOTE(R.string.search_filter_type_note),
    ANY(R.string.search_filter_type_any);
}

enum class NoteStatus {
    NORMAL,
    ARCHIVED,
    DELETED,
}

enum class SearchInOption {
    ATTACHMENT_NAMES,
    TITLES,
    CONTENT,
    TAGS,
}

data class SearchFilters(
    val tags: Map<Long, FilterMode> = emptyMap(),
    val searchTagsForText: Boolean = true,
    val searchAttachmentNames: Boolean = true,
    val searchNoteTitles: Boolean = true,
    val searchNoteContent: Boolean = true,
    val includeNormal: Boolean = true,
    val includeArchived: Boolean = true,
    val noteType: NoteTypeFilter = NoteTypeFilter.ANY,
    val includeDeleted: Boolean = false,
    val excludedNotebookIds: Set<Long> = emptySet(),
    val includeNotesWithoutNotebook: Boolean = true,
    val includedNotebookIds: Set<Long>? = null,
) {
    val hasActiveFilters: Boolean
        get() = tags.values.any { it != FilterMode.ALLOW } ||
        !includeNormal ||
        !includeArchived ||
        noteType != NoteTypeFilter.ANY ||
        includeDeleted ||
        includedNotebookIds != null ||
        excludedNotebookIds.isNotEmpty() ||
        !includeNotesWithoutNotebook

    fun hasSearchCriteria(query: String): Boolean =
        query.isNotBlank() || tags.values.any { it != FilterMode.ALLOW }

    fun matches(note: Note): Boolean =
        matchesResultFilters(note) && matchesTags(note)

    fun matchesSearchCriteria(note: Note, notebooks: List<Notebook>, query: String): Boolean =
        matchesTags(note) && (query.isBlank() || matchesSearchText(note, notebooks, query))

    fun matchesResultFilters(note: Note): Boolean {
        val notebookIncluded = if (includedNotebookIds != null) {
            note.notebookId?.let { it in includedNotebookIds } ?: includeNotesWithoutNotebook
        } else {
            note.notebookId?.let { it !in excludedNotebookIds } ?: includeNotesWithoutNotebook
        }
        val statusIncluded = when {
            note.isDeleted -> includeDeleted
            note.isArchived -> includeArchived
            else -> includeNormal
        }
        return statusIncluded &&
            (noteType == NoteTypeFilter.ANY ||
                (noteType == NoteTypeFilter.LIST && note.isList) ||
                (noteType == NoteTypeFilter.NOTE && !note.isList)) &&
            (includeDeleted || !note.isDeleted) &&
            notebookIncluded
    }

    private fun matchesTags(note: Note): Boolean {
        val noteTagIds = note.tags.mapTo(mutableSetOf()) { it.id }
        return matchesSelection(noteTagIds, tags)
    }

    fun includesStatus(status: NoteStatus) = when (status) {
        NoteStatus.NORMAL -> includeNormal
        NoteStatus.ARCHIVED -> includeArchived
        NoteStatus.DELETED -> includeDeleted
    }

    fun canUncheckStatus() =
        listOf(includeNormal, includeArchived, includeDeleted).count { it } > 1

    fun includesSearchIn(option: SearchInOption) = when (option) {
        SearchInOption.ATTACHMENT_NAMES -> searchAttachmentNames
        SearchInOption.TITLES -> searchNoteTitles
        SearchInOption.CONTENT -> searchNoteContent
        SearchInOption.TAGS -> searchTagsForText
    }

    fun canUncheckSearchIn() =
        SearchInOption.entries.count(::includesSearchIn) > 1

    fun matchesSearchText(note: Note, notebooks: List<Notebook>, query: String): Boolean {
        fun String.matches() = contains(query, ignoreCase = true)

        return (searchNoteContent && when (note.isList) {
            true -> note.taskList.any { it.content.matches() }
            false -> note.content.matches()
        }) ||
            (searchNoteTitles && note.title.matches()) ||
            (searchTagsForText && note.tags.any { it.name.matches() }) ||
            (searchAttachmentNames && note.attachments.any { it.description.matches() }) ||
            notebooks.any { it.name.matches() && it.id == note.notebookId }
    }

    fun includesNotebook(notebookId: Long) = includedNotebookIds?.let {
        notebookId in it
    } ?: (notebookId !in excludedNotebookIds)

    fun canUncheckNotebook(availableNotebookIds: Collection<Long>): Boolean {
        val includedOptionCount =
            availableNotebookIds.count(::includesNotebook) +
                if (includeNotesWithoutNotebook) 1 else 0
        return includedOptionCount > 1
    }
}

private fun <T> matchesSelection(values: Set<T>, selections: Map<T, FilterMode>): Boolean {
    val included = selections.filterValues { it == FilterMode.INCLUDE }.keys
    val required = selections.filterValues { it == FilterMode.REQUIRE }.keys
    val excluded = selections.filterValues { it == FilterMode.EXCLUDE }.keys

    return (included.isEmpty() || included.any { it in values }) &&
        required.all { it in values } &&
        excluded.none { it in values }
}
