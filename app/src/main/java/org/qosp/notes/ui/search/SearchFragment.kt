package org.qosp.notes.ui.search

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.appcompat.widget.Toolbar
import androidx.core.widget.doAfterTextChanged
import androidx.navigation.NavDirections
import androidx.navigation.fragment.FragmentNavigatorExtras
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.qosp.notes.R
import org.qosp.notes.data.model.Note
import org.qosp.notes.databinding.FragmentSearchBinding
import org.qosp.notes.databinding.LayoutNoteBinding
import org.qosp.notes.ui.common.AbstractNotesFragment
import org.qosp.notes.ui.utils.collect
import org.qosp.notes.ui.utils.navigateSafely
import org.qosp.notes.ui.utils.requestFocusAndKeyboard
import org.qosp.notes.ui.utils.viewBinding

class SearchFragment : AbstractNotesFragment(resId = R.layout.fragment_search) {
    private val binding by viewBinding(FragmentSearchBinding::bind)
    private val args: SearchFragmentArgs by navArgs()
    private var filterMenuItem: MenuItem? = null

    override val currentDestinationId: Int = R.id.fragment_search
    override val model: SearchViewModel by viewModel()

    override val isSelectionEnabled = false
    override val hasMenu: Boolean = true

    override val recyclerView: RecyclerView
        get() = binding.recyclerSearch
    override val swipeRefreshLayout: SwipeRefreshLayout
        get() = binding.layoutSwipeRefresh
    override val emptyIndicator: View
        get() = binding.indicatorNotesEmpty
    override val toolbar: Toolbar
        get() = binding.toolbar

    override fun actionToTags(noteId: Long): NavDirections =
        SearchFragmentDirections.actionSearchToTags().setNoteId(noteId)

    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        super.onCreateOptionsMenu(menu, inflater)
        inflater.inflate(R.menu.search, menu)
        filterMenuItem = menu.findItem(R.id.action_filter_search)
        updateFilterMenuItem(model.filters.value)
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_filter_search -> {
                SearchFilterDialog().show(childFragmentManager, "search-filter")
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        recyclerAdapter.searchMode = true

        binding.editTextSearch.doAfterTextChanged { text ->
            model.setSearchQuery(text.toString())
        }

        if (args.tagId >= 0L) {
            model.clearTagFilters()
            model.setTagFilter(args.tagId, FilterMode.REQUIRE)
        }

        model.filters.collect(viewLifecycleOwner) { filters ->
            updateFilterMenuItem(filters)
        }

        when {
            !model.isFirstLoad -> return
            args.tagId >= 0L -> Unit
            args.searchQuery.isNotEmpty() -> {
                binding.editTextSearch.setText(args.searchQuery)
                binding.editTextSearch.requestFocusAndMoveCaret()
            }
            binding.editTextSearch.text?.isEmpty() == true -> {
                binding.editTextSearch.requestFocusAndKeyboard()
            }
        }

        if (args.searchArchivedOnly) {
            model.setNoteStatusScope(NoteStatus.ARCHIVED)
        } else if (args.searchDeletedOnly) {
            model.setNoteStatusScope(NoteStatus.DELETED)
        }
        if (args.searchNotebookId >= 0L) {
            model.setNotebookScope(args.searchNotebookId.takeIf { it != 0L })
        }

        model.isFirstLoad = false
    }

    override fun onNoteClick(noteId: Long, position: Int, viewBinding: LayoutNoteBinding) {
        applyNavToEditorAnimation(position)
        findNavController().navigateSafely(
            SearchFragmentDirections.actionSearchToEditor("editor_$noteId").setNoteId(noteId),
            FragmentNavigatorExtras(viewBinding.root to "editor_$noteId")
        )
    }

    override fun onNoteLongClick(noteId: Long, position: Int, viewBinding: LayoutNoteBinding): Boolean {
        showMenuForNote(position, isSelectionEnabled = false)
        return true
    }

    override fun onNotesChanged(notes: List<Note>) {
        val shouldShowResults =
            model.filters.value.hasSearchCriteria(binding.editTextSearch.text?.toString().orEmpty())

        binding.indicatorTextView.text =
            if (notes.isEmpty() && shouldShowResults) getString(R.string.indicator_no_results_found)
            else getString(R.string.indicator_search_empty)

        if (shouldShowResults)
            recyclerAdapter.submitList(notes)
        else
            recyclerAdapter.submitList(listOf())
    }

    override fun onDestroyView() {
        filterMenuItem = null
        super.onDestroyView()
    }

    private fun updateFilterMenuItem(filters: SearchFilters) {
        val item = filterMenuItem ?: return
        val isActive = filters.hasActiveFilters

        item.title = getString(
            if (isActive) R.string.action_filter_applied else R.string.action_filter
        )
        item.setIcon(if (isActive) R.drawable.ic_filter_active else R.drawable.ic_filter)
    }
}
