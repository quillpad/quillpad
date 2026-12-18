package org.qosp.notes.ui.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import me.msoul.datastore.defaultOf
import org.qosp.notes.R
import org.qosp.notes.data.model.Tag
import org.qosp.notes.data.repo.TagRepository
import org.qosp.notes.preferences.PreferenceRepository
import org.qosp.notes.preferences.SortTagsMethod

enum class TagGroup(val id: Long, val label: Int) {
    APPLIED(-1L, R.string.tags_group_applied),
    APPLIED_TO_SOME(-3L, R.string.tags_group_applied_to_some),
    UNAPPLIED(-2L, R.string.tags_group_unapplied),
}

data class TagData(
    val tag: Tag,
    val inNote: Boolean,
    val isPartial: Boolean = false,
    val group: TagGroup? = null,
    val isCollapsed: Boolean = false,
) {
    val isGroupHeader: Boolean
        get() = group != null
}

class TagsViewModel(
    private val tagRepository: TagRepository,
    private val preferenceRepository: PreferenceRepository
) : ViewModel() {

    fun getData(noteId: Long? = null): Flow<List<TagData>> {
        return when (noteId) {
            null -> tagRepository.getAll().map { tags ->
                tags.map { TagData(it, false) }
            }

            else -> tagRepository.getByNoteId(noteId).flatMapLatest { noteTags ->
                tagRepository.getAll().map { tags ->
                    tags.map { TagData(it, it in noteTags) }
                }
            }
        }
    }

    fun getData(noteIds: List<Long>): Flow<List<TagData>> {
        require(noteIds.isNotEmpty())
        val noteTags = noteIds.map { noteId ->
            tagRepository.getByNoteId(noteId).map { tags ->
                tags.mapTo(mutableSetOf()) { it.id }
            }
        }
        return combine(noteTags) { it.toList() }.combine(tagRepository.getAll()) { tagsByNote, tags ->
            tags.map { tag ->
                val count = tagsByNote.count { tag.id in it }
                TagData(tag, count == noteIds.size, count in 1 until noteIds.size)
            }
        }
    }

    suspend fun getNoteCountByTagId(tagId: Long, showHiddenNotes: Boolean): Int {
        return withContext(Dispatchers.IO) {
            tagRepository.getNoteCountByTagId(tagId, showHiddenNotes)
        }
    }

    fun getSortTagsMethod(): String {
        return runBlocking {
            return@runBlocking preferenceRepository
                .getAll()
                .map { it.sortTagsMethod }
                .first()
                .name
        }
    }

    suspend fun insert(tag: Tag): Long {
        return withContext(Dispatchers.IO) {
            tagRepository.insert(tag)
        }
    }

    fun delete(vararg tags: Tag) {
        viewModelScope.launch(Dispatchers.IO) {
            tagRepository.delete(*tags)
        }
    }

    fun addTagToNote(tagId: Long, noteId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            tagRepository.addTagToNote(tagId, noteId)
        }
    }

    fun deleteTagFromNote(tagId: Long, noteId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            tagRepository.deleteTagFromNote(tagId, noteId)
        }
    }

    fun setTagForNotes(tagId: Long, noteIds: List<Long>, include: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            noteIds.forEach { noteId ->
                if (include) tagRepository.addTagToNote(tagId, noteId)
                else tagRepository.deleteTagFromNote(tagId, noteId)
            }
        }
    }

    data class TagDataList(
        val tagsList: MutableList<TagData> = mutableListOf(),
        val sortTagsMethod: SortTagsMethod = defaultOf()
    )

}
