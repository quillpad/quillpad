package org.qosp.notes.ui.search

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.ListPopupWindow
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.qosp.notes.R
import org.qosp.notes.data.model.Notebook
import org.qosp.notes.data.model.Tag
import org.qosp.notes.databinding.DialogSearchFilterBinding
import org.qosp.notes.ui.common.BaseDialog
import org.qosp.notes.ui.common.setButton
import org.qosp.notes.ui.utils.collect

class SearchFilterDialog : BaseDialog<DialogSearchFilterBinding>() {
    private val model: SearchViewModel by viewModel(ownerProducer = { requireParentFragment() })
    private var filterAdapter: SearchFilterDialogAdapter? = null
    private var allTags: List<Tag> = emptyList()
    private var visibleTags: List<Tag> = emptyList()
    private var allNotebooks: List<Notebook> = emptyList()
    private var filters = SearchFilters()
    private var bulkMode: FilterMode? = null
    private var tagSearchQuery = ""
    private val collapsedSections = SearchFilterSection.entries.toMutableSet()
    private var currentStickySection: SearchFilterSection? = null

    override fun createBinding(inflater: LayoutInflater) =
        DialogSearchFilterBinding.inflate(inflater)

    override fun onStart() {
        super.onStart()
        dialog.window?.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        dialog.setTitle(R.string.action_filter)
        dialog.setButton(AlertDialog.BUTTON_POSITIVE, getString(R.string.action_done), null, null)
        dialog.setButton(AlertDialog.BUTTON_NEUTRAL, getString(R.string.search_filter_reset), this) {
            bulkMode = null
            submitFilterRows()
            model.resetFilters()
        }

        filterAdapter = SearchFilterDialogAdapter(
            modeLabels = resources.getStringArray(R.array.search_tag_filter_modes).toList(),
            onSectionClick = ::toggleSection,
            onToggle = ::onToggle,
            onTagSearch = ::onTagSearch,
            onTagModeClick = ::showTagModeMenu,
            onTagBulkModeClick = ::showTagBulkModeMenu,
            onTypeClick = ::showTypeMenu,
        )
        binding.recyclerSearchFilters.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = filterAdapter
        }
        setupStickyHeader()
        submitFilterRows()

        model.tags.collect(this) {
            allTags = it
            submitFilterRows()
            applyBulkModeToVisibleTags()
        }
        model.notebooks.collect(this) {
            allNotebooks = it
            submitFilterRows()
        }
        model.filters.collect(this) {
            filters = it
            submitFilterRows()
        }
    }

    private fun onToggle(toggle: SearchFilterToggle, checked: Boolean): Boolean =
        when (toggle) {
            is SearchFilterToggle.SearchIn -> model.setSearchInIncluded(toggle.option, checked)
            is SearchFilterToggle.Status -> model.setNoteStatusIncluded(toggle.status, checked)
            is SearchFilterToggle.Notebook -> model.setNotebookIncluded(
                toggle.id,
                checked,
                allNotebooks.map { it.id },
            )
        }

    private fun toggleSection(section: SearchFilterSection) {
        if (!collapsedSections.add(section)) collapsedSections.remove(section)
        submitFilterRows()
    }

    private fun submitFilterRows() {
        visibleTags = allTags.filter {
            it.name.contains(tagSearchQuery.trim(), ignoreCase = true)
        }
        val rows = buildList {
            SearchFilterSection.entries.forEach { section ->
                val expanded = section !in collapsedSections
                add(SearchFilterRow.Header(section, expanded))
                if (!expanded) return@forEach

                when (section) {
                    SearchFilterSection.SEARCH_IN -> {
                        listOf(
                            SearchInOption.ATTACHMENT_NAMES to R.string.search_filter_attachment_names,
                            SearchInOption.TITLES to R.string.search_filter_note_titles,
                            SearchInOption.CONTENT to R.string.search_filter_note_content,
                            SearchInOption.TAGS to R.string.search_filter_tags,
                        ).forEach { (option, title) ->
                            val checked = filters.includesSearchIn(option)
                            add(
                                SearchFilterRow.Toggle(
                                    title = getString(title),
                                    checked = checked,
                                    enabled = !checked || filters.canUncheckSearchIn(),
                                    action = SearchFilterToggle.SearchIn(option),
                                )
                            )
                        }
                    }

                    SearchFilterSection.NOTEBOOKS -> {
                        val canUncheck = filters.canUncheckNotebook(allNotebooks.map { it.id })
                        add(
                            SearchFilterRow.Toggle(
                                title = getString(R.string.search_filter_no_notebook),
                                checked = filters.includeNotesWithoutNotebook,
                                enabled = !filters.includeNotesWithoutNotebook || canUncheck,
                                action = SearchFilterToggle.Notebook(null),
                            )
                        )
                        allNotebooks.forEach { notebook ->
                            val included = filters.includesNotebook(notebook.id)
                            add(
                                SearchFilterRow.Toggle(
                                    title = notebook.name,
                                    checked = included,
                                    enabled = !included || canUncheck,
                                    action = SearchFilterToggle.Notebook(notebook.id),
                                )
                            )
                        }
                    }

                    SearchFilterSection.STATUS -> {
                        listOf(
                            NoteStatus.NORMAL to R.string.search_filter_normal,
                            NoteStatus.ARCHIVED to R.string.search_filter_archived,
                            NoteStatus.DELETED to R.string.search_filter_deleted,
                        ).forEach { (status, title) ->
                            val checked = filters.includesStatus(status)
                            add(
                                SearchFilterRow.Toggle(
                                    title = getString(title),
                                    checked = checked,
                                    enabled = !checked || filters.canUncheckStatus(),
                                    action = SearchFilterToggle.Status(status),
                                )
                            )
                        }
                    }

                    SearchFilterSection.TAGS -> {
                        add(SearchFilterRow.TagSearch(tagSearchQuery))
                        add(
                            SearchFilterRow.TagBulkMode(
                                getString(bulkMode?.let(::getModeLabel) ?: R.string.search_filter_allow)
                            )
                        )
                        visibleTags.forEach { tag ->
                            add(
                                SearchFilterRow.TagFilter(
                                    tag = tag,
                                    mode = filters.tags[tag.id] ?: FilterMode.ALLOW,
                                )
                            )
                        }
                    }

                    SearchFilterSection.TYPE -> {
                        add(SearchFilterRow.TypeSelector(getString(filters.noteType.label)))
                    }
                }
            }
        }

        filterAdapter?.submitList(rows) {
            binding.recyclerSearchFilters.post {
                updateStickyHeader()
            }
        }
    }

    private fun setupStickyHeader() {
        binding.recyclerSearchFilters.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                updateStickyHeader()
            }
        })
        binding.stickySectionHeader.setOnClickListener {
            currentStickySection?.let(::toggleSection)
        }
    }

    private fun updateStickyHeader() {
        val adapter = filterAdapter ?: return
        val layoutManager = binding.recyclerSearchFilters.layoutManager as? LinearLayoutManager ?: return
        val firstVisiblePosition = layoutManager.findFirstVisibleItemPosition()
        val headers = adapter.currentList.withIndex().filter { it.value is SearchFilterRow.Header }
        val activeHeader = headers.lastOrNull { it.index <= firstVisiblePosition }
            ?.value as? SearchFilterRow.Header

        if (activeHeader == null) {
            hideStickyHeader()
            return
        }

        val activePosition = adapter.headerPosition(activeHeader.section)
        val activeView = layoutManager.findViewByPosition(activePosition)
        if (activeView != null && activeView.top >= 0) {
            hideStickyHeader()
            return
        }

        currentStickySection = activeHeader.section
        binding.stickySectionHeader.setText(activeHeader.section.title)
        binding.stickySectionHeader.setCompoundDrawablesRelativeWithIntrinsicBounds(
            0,
            0,
            if (activeHeader.expanded) R.drawable.ic_up else R.drawable.ic_down,
            0,
        )
        binding.stickySectionHeader.isVisible = true

        val nextHeaderPosition = headers.firstOrNull { it.index > activePosition }?.index
        val nextHeaderTop = nextHeaderPosition
            ?.let(layoutManager::findViewByPosition)
            ?.top
        binding.stickySectionHeader.translationY = nextHeaderTop
            ?.let { minOf(0f, (it - binding.stickySectionHeader.height).toFloat()) }
            ?: 0f

        if (binding.stickySectionHeader.height == 0) {
            binding.stickySectionHeader.doOnLayout { updateStickyHeader() }
        }
    }

    private fun hideStickyHeader() {
        currentStickySection = null
        binding.stickySectionHeader.isVisible = false
        binding.stickySectionHeader.translationY = 0f
    }

    private fun onTagSearch(query: String) {
        tagSearchQuery = query
        submitFilterRows()
        applyBulkModeToVisibleTags()
    }

    private fun showTagModeMenu(tagId: Long, anchor: View) {
        val modes = FilterMode.entries
        val modeLabels = resources.getStringArray(R.array.search_tag_filter_modes).toList()
        ListPopupWindow(requireContext()).apply {
            anchorView = anchor
            setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, modeLabels))
            setContentWidth(calculateModePopupWidth(requireContext(), modeLabels))
            isModal = true
            setOnItemClickListener { _, _, position, _ ->
                modes.getOrNull(position)?.let { model.setTagFilter(tagId, it) }
                dismiss()
            }
        }.show()
    }

    private fun showTagBulkModeMenu(anchor: View) {
        val modes = FilterMode.entries
        val modeLabels = resources.getStringArray(R.array.search_tag_filter_modes).toList()
        ListPopupWindow(requireContext()).apply {
            anchorView = anchor
            setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, modeLabels))
            setContentWidth(calculateModePopupWidth(requireContext(), modeLabels))
            isModal = true
            setOnItemClickListener { _, _, position, _ ->
                bulkMode = modes.getOrNull(position)
                submitFilterRows()
                applyBulkModeToVisibleTags()
                dismiss()
            }
        }.show()
    }

    private fun showTypeMenu(anchor: View) {
        val types = NoteTypeFilter.entries
        val typeLabels = types.map { getString(it.label) }
        ListPopupWindow(requireContext()).apply {
            anchorView = anchor
            setAdapter(ArrayAdapter(requireContext(), android.R.layout.simple_list_item_1, typeLabels))
            setContentWidth(calculateModePopupWidth(requireContext(), typeLabels))
            isModal = true
            setOnItemClickListener { _, _, position, _ ->
                types.getOrNull(position)?.let(model::setNoteTypeFilter)
                dismiss()
            }
        }.show()
    }

    private fun applyBulkModeToVisibleTags() {
        bulkMode?.let { mode ->
            model.setTagFilters(visibleTags.map { it.id }, mode)
        }
    }

    private fun getModeLabel(mode: FilterMode): Int =
        when (mode) {
            FilterMode.ALLOW -> R.string.search_filter_allow
            FilterMode.INCLUDE -> R.string.search_filter_include
            FilterMode.REQUIRE -> R.string.search_filter_require
            FilterMode.EXCLUDE -> R.string.search_filter_exclude
        }

    override fun onDestroyView() {
        filterAdapter = null
        currentStickySection = null
        super.onDestroyView()
    }
}
