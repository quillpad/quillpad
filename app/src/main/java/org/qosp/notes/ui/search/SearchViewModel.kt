package org.qosp.notes.ui.search

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.qosp.notes.data.model.Note
import org.qosp.notes.data.model.Notebook
import org.qosp.notes.data.repo.NoteRepository
import org.qosp.notes.data.repo.NotebookRepository
import org.qosp.notes.data.repo.TagRepository
import org.qosp.notes.data.sync.core.BackendProvider
import org.qosp.notes.preferences.PreferenceRepository
import org.qosp.notes.preferences.SortMethod
import org.qosp.notes.ui.common.AbstractNotesViewModel

class SearchViewModel(
    noteRepository: NoteRepository,
    notebookRepository: NotebookRepository,
    tagRepository: TagRepository,
    preferenceRepository: PreferenceRepository,
    backendProvider: BackendProvider,
) : AbstractNotesViewModel(preferenceRepository, backendProvider) {
    private val searchKeyData: MutableStateFlow<String> = MutableStateFlow("")
    private val _filters = MutableStateFlow(SearchFilters())
    val filters = _filters.asStateFlow()
    val tags = tagRepository.getAll().map { tags -> tags.sortedBy { it.name } }
    val notebooks = notebookRepository.getAll().map { notebooks ->
        notebooks.sortedBy { it.name.lowercase() }
    }

    var isFirstLoad = true

    override val provideNotes = { sortMethod: SortMethod ->
        notebooks.distinctUntilChanged().flatMapLatest { notebooks ->
            combine(searchKeyData.debounce(300).distinctUntilChanged(), filters) { searchKey, filters ->
                searchKey to filters
            }.flatMapLatest { (searchKey, filters) ->
                noteRepository
                    .getAll(sortMethod)
                    .map { notes ->
                        getSearchResults(
                            searchKey.trim(),
                            notes,
                            notebooks,
                            filters,
                        )
                    }
            }
        }
    }

    private fun getSearchResults(
        searchKey: String,
        notes: List<Note>,
        notebooks: List<Notebook>,
        filters: SearchFilters,
    ): List<Note> {
        if (!filters.hasSearchCriteria(searchKey)) return emptyList()
        return notes.filter { note ->
            filters.matchesSearchCriteria(note, notebooks, searchKey) &&
                filters.matchesResultFilters(note)
        }
    }

    fun setSearchQuery(query: String) = viewModelScope.launch {
        searchKeyData.emit(query)
    }

    fun setTagFilter(tagId: Long, mode: FilterMode) {
        _filters.update { current ->
            current.copy(
                tags = if (mode == FilterMode.ALLOW) {
                    current.tags - tagId
                } else {
                    current.tags + (tagId to mode)
                }
            )
        }
    }

    fun setTagFilters(tagIds: Collection<Long>, mode: FilterMode) {
        _filters.update { current ->
            val updatedTags = current.tags.toMutableMap()
            tagIds.forEach { tagId ->
                if (mode == FilterMode.ALLOW) updatedTags.remove(tagId)
                else updatedTags[tagId] = mode
            }
            current.copy(tags = updatedTags)
        }
    }

    fun clearTagFilters() {
        _filters.update { current -> current.copy(tags = emptyMap()) }
    }

    fun resetFilters() {
        _filters.update { current ->
            SearchFilters(searchTagsForText = current.searchTagsForText)
        }
    }

    fun setNotebookIncluded(
        notebookId: Long?,
        include: Boolean,
        availableNotebookIds: Collection<Long>,
    ): Boolean {
        val current = _filters.value
        if (!include && !current.canUncheckNotebook(availableNotebookIds)) {
            return false
        }

        val includedNotebookIds = availableNotebookIds
            .filterTo(mutableSetOf()) { current.includesNotebook(it) }
            .apply {
                if (notebookId != null) {
                    if (include) add(notebookId) else remove(notebookId)
                }
            }
        val includeNotesWithoutNotebook =
            if (notebookId == null) include else current.includeNotesWithoutNotebook

        _filters.value = current.copy(
            excludedNotebookIds = availableNotebookIds.filterNot { it in includedNotebookIds }.toSet(),
            includeNotesWithoutNotebook = includeNotesWithoutNotebook,
            includedNotebookIds = null,
        )
        return true
    }

    fun setSearchInIncluded(option: SearchInOption, include: Boolean): Boolean {
        val current = _filters.value
        if (!include && !current.canUncheckSearchIn()) return false

        _filters.value = when (option) {
            SearchInOption.ATTACHMENT_NAMES -> current.copy(searchAttachmentNames = include)
            SearchInOption.TITLES -> current.copy(searchNoteTitles = include)
            SearchInOption.CONTENT -> current.copy(searchNoteContent = include)
            SearchInOption.TAGS -> current.copy(searchTagsForText = include)
        }
        return true
    }

    fun setNoteStatusIncluded(status: NoteStatus, include: Boolean): Boolean {
        val current = _filters.value
        if (!include && !current.canUncheckStatus()) return false

        _filters.value = when (status) {
            NoteStatus.NORMAL -> current.copy(includeNormal = include)
            NoteStatus.ARCHIVED -> current.copy(includeArchived = include)
            NoteStatus.DELETED -> current.copy(includeDeleted = include)
        }
        return true
    }

    fun setNoteStatusScope(status: NoteStatus) {
        _filters.update { current ->
            current.copy(
                includeNormal = status == NoteStatus.NORMAL,
                includeArchived = status == NoteStatus.ARCHIVED,
                includeDeleted = status == NoteStatus.DELETED,
            )
        }
    }

    fun setNotebookScope(notebookId: Long?) {
        _filters.update { current ->
            current.copy(
                includeNotesWithoutNotebook = notebookId == null,
                includedNotebookIds = notebookId?.let { setOf(it) } ?: emptySet(),
                excludedNotebookIds = emptySet(),
            )
        }
    }

    fun setNoteTypeFilter(type: NoteTypeFilter) {
        _filters.update { current -> current.copy(noteType = type) }
    }

}
