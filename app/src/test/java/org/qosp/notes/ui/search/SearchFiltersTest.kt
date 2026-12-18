package org.qosp.notes.ui.search

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.qosp.notes.data.model.Attachment
import org.qosp.notes.data.model.Note
import org.qosp.notes.data.model.NoteTask
import org.qosp.notes.data.model.Notebook
import org.qosp.notes.data.model.Tag

class SearchFiltersTest {
    @Test
    fun activeFiltersAreDetected() {
        assertFalse(SearchFilters().hasActiveFilters)
        assertFalse(SearchFilters(tags = mapOf(1L to FilterMode.ALLOW)).hasActiveFilters)
        assertTrue(SearchFilters(tags = mapOf(1L to FilterMode.INCLUDE)).hasActiveFilters)
    }

    @Test
    fun searchingTagNamesDoesNotCountAsAnActiveFilter() {
        assertFalse(SearchFilters(searchTagsForText = true).hasActiveFilters)
    }

    @Test
    fun searchRequiresTextOrNonAllowTags() {
        assertFalse(SearchFilters().hasSearchCriteria(""))
        assertFalse(SearchFilters(noteType = NoteTypeFilter.NOTE).hasSearchCriteria(""))
        assertFalse(SearchFilters(excludedNotebookIds = setOf(1L)).hasSearchCriteria(""))
        assertTrue(SearchFilters().hasSearchCriteria("needle"))
        assertTrue(SearchFilters(tags = mapOf(1L to FilterMode.INCLUDE)).hasSearchCriteria(""))
        assertTrue(SearchFilters(tags = mapOf(1L to FilterMode.REQUIRE)).hasSearchCriteria(""))
        assertTrue(SearchFilters(tags = mapOf(1L to FilterMode.EXCLUDE)).hasSearchCriteria(""))
        assertFalse(SearchFilters(tags = mapOf(1L to FilterMode.ALLOW)).hasSearchCriteria(""))
    }

    @Test
    fun resultFiltersOnlyNarrowSearchResults() {
        val note = Note(title = "needle", isArchived = true, isList = true, notebookId = 1L)
        val filters = SearchFilters(
            includeArchived = false,
            noteType = NoteTypeFilter.NOTE,
            excludedNotebookIds = setOf(1L),
        )

        assertFalse(filters.hasSearchCriteria(""))
        assertTrue(filters.hasSearchCriteria("needle"))
        assertTrue(filters.matchesSearchCriteria(note, emptyList(), "needle"))
        assertFalse(filters.matchesResultFilters(note))
    }

    @Test
    fun searchInFiltersRequireAtLeastOneOption() {
        val defaults = SearchFilters()
        assertTrue(defaults.canUncheckSearchIn())
        assertFalse(
            SearchFilters(
                searchAttachmentNames = false,
                searchNoteTitles = false,
                searchNoteContent = false,
                searchTagsForText = true,
            ).canUncheckSearchIn()
        )
        assertFalse(
            SearchFilters(
                searchAttachmentNames = false,
                searchNoteTitles = false,
                searchNoteContent = false,
                searchTagsForText = false,
            ).canUncheckSearchIn()
        )
    }

    @Test
    fun noteCategoryFiltersUseRequestedDefaultsAndCanBeChanged() {
        val defaults = SearchFilters()
        assertTrue(defaults.matches(Note()))
        assertTrue(defaults.matches(Note(isArchived = true)))
        assertTrue(defaults.matches(Note(isList = true)))
        assertFalse(defaults.matches(Note(isDeleted = true)))
        assertFalse(defaults.hasActiveFilters)

        assertFalse(SearchFilters(includeArchived = false).matches(Note(isArchived = true)))
        assertFalse(SearchFilters(noteType = NoteTypeFilter.NOTE).matches(Note(isList = true)))
        assertFalse(SearchFilters(noteType = NoteTypeFilter.LIST).matches(Note(isList = false)))
        assertTrue(SearchFilters(noteType = NoteTypeFilter.LIST).matches(Note(isList = true)))
        assertTrue(SearchFilters(noteType = NoteTypeFilter.NOTE).matches(Note(isList = false)))
        assertTrue(SearchFilters(includeDeleted = true).matches(Note(isDeleted = true)))
        assertTrue(SearchFilters(includeArchived = false).hasActiveFilters)
        assertTrue(SearchFilters(noteType = NoteTypeFilter.NOTE).hasActiveFilters)
        assertTrue(SearchFilters(includeDeleted = true).hasActiveFilters)
    }

    @Test
    fun statusFiltersRequireAtLeastOneStatus() {
        val filters = SearchFilters()

        assertTrue(filters.canUncheckStatus())
        assertFalse(
            SearchFilters(
                includeNormal = false,
                includeArchived = false,
                includeDeleted = true,
            ).canUncheckStatus()
        )
        assertFalse(
            SearchFilters(
                includeNormal = false,
                includeArchived = false,
                includeDeleted = false,
            ).canUncheckStatus()
        )
        assertFalse(
            SearchFilters(includeNormal = false, includeArchived = false)
                .matches(Note())
        )
        assertTrue(
            SearchFilters(includeNormal = false, includeArchived = false, includeDeleted = true)
                .matches(Note(isDeleted = true))
        )
        assertTrue(
            SearchFilters(includeNormal = false, includeArchived = false, includeDeleted = true)
                .hasActiveFilters
        )
    }

    @Test
    fun notebookFiltersIncludeAllNotebooksAndCanExcludeIndividualOnes() {
        val defaults = SearchFilters()
        assertTrue(defaults.matches(Note(notebookId = 1L)))
        assertTrue(defaults.matches(Note()))
        assertFalse(defaults.hasActiveFilters)

        val filtered = SearchFilters(
            excludedNotebookIds = setOf(1L),
            includeNotesWithoutNotebook = false,
        )
        assertFalse(filtered.matches(Note(notebookId = 1L)))
        assertTrue(filtered.matches(Note(notebookId = 2L)))
        assertFalse(filtered.matches(Note()))
        assertTrue(filtered.hasActiveFilters)
    }

    @Test
    fun notebookScopeIncludesOnlyTheSelectedNotebookOrUnassignedNotes() {
        val notebookScope = SearchFilters(
            includedNotebookIds = setOf(1L),
            includeNotesWithoutNotebook = false,
        )
        assertTrue(notebookScope.matches(Note(notebookId = 1L)))
        assertFalse(notebookScope.matches(Note(notebookId = 2L)))
        assertFalse(notebookScope.matches(Note()))

        val defaultNotebookScope = SearchFilters(
            includedNotebookIds = emptySet(),
            includeNotesWithoutNotebook = true,
        )
        assertFalse(defaultNotebookScope.matches(Note(notebookId = 1L)))
        assertTrue(defaultNotebookScope.matches(Note()))
        assertTrue(defaultNotebookScope.hasActiveFilters)
    }

    @Test
    fun cannotUncheckTheLastIncludedNotebook() {
        val filters = SearchFilters()

        assertTrue(filters.canUncheckNotebook(listOf(1L)))
        assertFalse(
            SearchFilters(includeNotesWithoutNotebook = false)
                .canUncheckNotebook(listOf(1L))
        )
        assertFalse(filters.canUncheckNotebook(emptyList()))
        assertTrue(
            SearchFilters(includeNotesWithoutNotebook = false)
                .canUncheckNotebook(listOf(1L, 2L))
        )
    }

    @Test
    fun textSearchFieldsCanBeEnabledIndependently() {
        val notebook = emptyList<Notebook>()
        val query = "needle"
        val taggedNote = Note(tags = listOf(Tag(name = query)))
        val titleNote = Note(title = query)
        val contentNote = Note(content = query)
        val listNote = Note(
            isList = true,
            taskList = listOf(NoteTask(id = 1L, content = query, isDone = false))
        )
        val attachmentNote = Note(attachments = listOf(Attachment(description = query)))

        assertTrue(SearchFilters().searchTagsForText)
        assertTrue(SearchFilters().matchesSearchText(taggedNote, notebook, query))
        assertFalse(
            SearchFilters(searchTagsForText = false)
                .matchesSearchText(taggedNote, notebook, query)
        )
        assertTrue(SearchFilters().matchesSearchText(titleNote, notebook, query))
        assertFalse(
            SearchFilters(searchNoteTitles = false)
                .matchesSearchText(titleNote, notebook, query)
        )
        assertTrue(SearchFilters().matchesSearchText(contentNote, notebook, query))
        assertFalse(
            SearchFilters(searchNoteContent = false)
                .matchesSearchText(contentNote, notebook, query)
        )
        assertTrue(SearchFilters().matchesSearchText(listNote, notebook, query))
        assertFalse(
            SearchFilters(searchNoteContent = false)
                .matchesSearchText(listNote, notebook, query)
        )
        assertTrue(SearchFilters().matchesSearchText(attachmentNote, notebook, query))
        assertFalse(
            SearchFilters(searchAttachmentNames = false)
                .matchesSearchText(attachmentNote, notebook, query)
        )
    }

    @Test
    fun includeMatchesAnySelectedTag() {
        val filters = SearchFilters(
            tags = mapOf(
                1L to FilterMode.INCLUDE,
                2L to FilterMode.INCLUDE,
            )
        )

        assertTrue(filters.matches(noteWithTags(1L)))
        assertTrue(filters.matches(noteWithTags(2L)))
        assertFalse(filters.matches(noteWithTags(3L)))
    }

    @Test
    fun requireMatchesAllSelectedTags() {
        val filters = SearchFilters(
            tags = mapOf(
                1L to FilterMode.REQUIRE,
                2L to FilterMode.REQUIRE,
            )
        )

        assertTrue(filters.matches(noteWithTags(1L, 2L)))
        assertFalse(filters.matches(noteWithTags(1L)))
    }

    @Test
    fun excludeRejectsNotesWithAnyExcludedTag() {
        val filters = SearchFilters(tags = mapOf(1L to FilterMode.EXCLUDE))

        assertTrue(filters.matches(noteWithTags(2L)))
        assertFalse(filters.matches(noteWithTags(1L, 2L)))
    }

    @Test
    fun allowDoesNotRestrictResults() {
        val filters = SearchFilters(tags = mapOf(1L to FilterMode.ALLOW))

        assertTrue(filters.matches(noteWithTags(2L)))
        assertTrue(filters.matches(Note()))
    }

    private fun noteWithTags(vararg ids: Long) = Note(
        tags = ids.map { Tag(name = "tag-$it", id = it) }
    )
}
