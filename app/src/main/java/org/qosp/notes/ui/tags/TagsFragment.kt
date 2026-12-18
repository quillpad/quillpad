package org.qosp.notes.ui.tags

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.appcompat.widget.Toolbar
import androidx.core.graphics.drawable.DrawableCompat
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.qosp.notes.R
import org.qosp.notes.data.model.Tag
import org.qosp.notes.databinding.FragmentTagsBinding
import org.qosp.notes.preferences.SortTagsMethod
import org.qosp.notes.ui.common.BaseDialog
import org.qosp.notes.ui.common.BaseFragment
import org.qosp.notes.ui.common.recycler.onBackPressedHandler
import org.qosp.notes.ui.tags.dialog.EditTagDialog
import org.qosp.notes.ui.tags.recycler.TagsRecyclerAdapter
import org.qosp.notes.ui.tags.recycler.TagsRecyclerListener
import org.qosp.notes.ui.utils.collect
import org.qosp.notes.ui.utils.getDrawableCompat
import org.qosp.notes.ui.utils.hideKeyboard
import org.qosp.notes.ui.utils.liftAppBarOnScroll
import org.qosp.notes.ui.utils.navigateSafely
import org.qosp.notes.ui.utils.resolveAttribute
import org.qosp.notes.ui.utils.showKeyboard
import org.qosp.notes.ui.utils.viewBinding
import org.qosp.notes.ui.utils.views.BottomSheet

class TagsFragment : BaseFragment(R.layout.fragment_tags) {
    private companion object {
        const val STATE_GROUP_APPLIED_TAGS = "STATE_GROUP_TAGS_BY_CHECKED"
        const val STATE_COLLAPSED_TAG_GROUPS = "STATE_COLLAPSED_TAG_GROUPS"
    }

    private val binding by viewBinding(FragmentTagsBinding::bind)
    val model: TagsViewModel by viewModel()

    protected var mainMenu: Menu? = null

    private val args: TagsFragmentArgs by navArgs()
    private val selectedNoteIds: List<Long>
        get() = args.selectedNoteIds?.toList().orEmpty()
    private val isMultiNoteSelection: Boolean
        get() = selectedNoteIds.isNotEmpty()
    private val canCheckTags: Boolean
        get() = args.noteId > 0L || isMultiNoteSelection

    private lateinit var adapter: TagsRecyclerAdapter
    private var allTags: List<TagData> = emptyList()
    private var groupAppliedTags = false
    private val collapsedTagGroups = mutableSetOf<TagGroup>()
    private var hideSearchOnBack: OnBackPressedCallback? = null

    override val toolbar: Toolbar
        get() = binding.layoutAppBar.toolbar
    override val toolbarTitle: String
        get() = getString(R.string.nav_tags)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        groupAppliedTags = savedInstanceState?.getBoolean(STATE_GROUP_APPLIED_TAGS) ?: false
        val savedCollapsedGroups = savedInstanceState?.getStringArray(STATE_COLLAPSED_TAG_GROUPS).orEmpty()
        collapsedTagGroups.addAll(
            TagGroup.entries.filter { it.name in savedCollapsedGroups }
        )
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_GROUP_APPLIED_TAGS, groupAppliedTags)
        outState.putStringArray(STATE_COLLAPSED_TAG_GROUPS, collapsedTagGroups.map { it.name }.toTypedArray())
        super.onSaveInstanceState(outState)
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()

        hideSearchOnBack = requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            enabled = false
        ) {
            hideTagSearch()
        }

        binding.editTextTagSearch.enableClearButton()
        binding.editTextTagSearch.doAfterTextChanged {
            updateSearchBackCallback()
            submitFilteredTags()
        }
        updateSearchBackCallback()

        enlistTags()

        binding.recyclerTags.liftAppBarOnScroll(
            binding.layoutAppBar.appBar,
            requireContext().resources.getDimension(R.dimen.app_bar_elevation)
        )

        binding.layoutAppBar.toolbarSelection.apply {
            inflateMenu(R.menu.tags_selected)
            setNavigationOnClickListener { onBackPressedHandler(adapter) }
            setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_delete_selected -> confirmDeleteTags(
                        adapter.getSelectedItems().map { it.tag }
                    )
                    R.id.action_select_all -> adapter.selectAllTags()
                }
                true
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.tags, menu)
        mainMenu = menu
        updateSearchMenuItem(binding.editTextTagSearch.isVisible)
        selectSortMethodItem()
    }

    @Deprecated("Deprecated in Java")
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId == R.id.action_search_tags) {
            toggleTagSearch()
            return true
        }
        if (item.itemId == R.id.action_group_tags_by_applied) {
            groupAppliedTags = !groupAppliedTags
            item.isChecked = groupAppliedTags
            submitFilteredTags()
            return true
        }

        when (item.itemId) {
            R.id.action_create_tag -> EditTagDialog.build(null).show(childFragmentManager, null)
            R.id.action_sort_tags_created_asc -> activityModel.setSortTagsMethod(SortTagsMethod.CREATION_ASC)
            R.id.action_sort_tags_created_desc -> activityModel.setSortTagsMethod(SortTagsMethod.CREATION_DESC)
            R.id.action_sort_tags_name_asc -> activityModel.setSortTagsMethod(SortTagsMethod.TITLE_ASC)
            R.id.action_sort_tags_name_desc -> activityModel.setSortTagsMethod(SortTagsMethod.TITLE_DESC)
        }
        enlistTags()
        selectSortMethodItem()
        return super.onOptionsItemSelected(item)
    }

    private fun toggleTagSearch() {
        if (binding.editTextTagSearch.isVisible) {
            hideTagSearch()
        } else {
            binding.editTextTagSearch.apply {
                isVisible = true
                requestFocus()
                selectAll()
                showKeyboard()
            }
            updateSearchBackCallback()
            updateSearchMenuItem(true)
        }
    }

    private fun hideTagSearch() {
        binding.editTextTagSearch.apply {
            hideKeyboard()
            text?.clear()
            clearFocus()
            isVisible = false
        }
        hideSearchOnBack?.isEnabled = false
        updateSearchMenuItem(false)
    }

    private fun updateSearchMenuItem(isOpen: Boolean) {
        val item = mainMenu?.findItem(R.id.action_search_tags) ?: return
        val icon = requireContext().getDrawableCompat(R.drawable.ic_search)?.mutate()
        if (isOpen) {
            icon?.let { drawable ->
                requireContext().resolveAttribute(R.attr.colorPrimary)?.let { color ->
                    DrawableCompat.setTint(drawable, color)
                }
            }
        }
        item.icon = icon
    }

    override fun onDestroyView() {
        adapter.listener = null
        hideSearchOnBack = null
        mainMenu = null
        super.onDestroyView()
    }

    private fun updateSearchBackCallback() {
        hideSearchOnBack?.isEnabled = binding.editTextTagSearch.isVisible
    }

    private fun enlistTags() {
        // Reading the settings: which tags sorting method is active?
        val sort = model.getSortTagsMethod()

        // Applying tags sorting.
        val sortedTagsList = model
            .getData(args.noteId.takeIf { it >= 0L })
            .map {
                when (sort) {
                    SortTagsMethod.CREATION_ASC.name -> it.sortedBy { it.tag.id }
                    SortTagsMethod.CREATION_DESC.name -> it.sortedByDescending { it.tag.id }
                    SortTagsMethod.TITLE_ASC.name -> it.sortedBy { it.tag.name }
                    SortTagsMethod.TITLE_DESC.name -> it.sortedByDescending { it.tag.name }
                    else -> it.sortedBy { it.tag.name }
                }
            }

        val tagData = if (isMultiNoteSelection) {
            model.getData(selectedNoteIds).map { tags ->
                when (sort) {
                    SortTagsMethod.CREATION_ASC.name -> tags.sortedBy { it.tag.id }
                    SortTagsMethod.CREATION_DESC.name -> tags.sortedByDescending { it.tag.id }
                    SortTagsMethod.TITLE_ASC.name -> tags.sortedBy { it.tag.name }
                    SortTagsMethod.TITLE_DESC.name -> tags.sortedByDescending { it.tag.name }
                    else -> tags.sortedBy { it.tag.name }
                }
            }
        } else {
            sortedTagsList
        }

        tagData.collect(viewLifecycleOwner) {
            allTags = it
            submitFilteredTags()
        }
    }

    private fun submitFilteredTags() {
        val query = binding.editTextTagSearch.text?.toString()?.trim().orEmpty()
        val filteredTags = allTags.filter {
            it.tag.name.contains(query, ignoreCase = true)
        }
        val displayedTags = if (canCheckTags && groupAppliedTags) {
            buildList {
                val groups = buildList {
                    add(TagGroup.APPLIED to filteredTags.filter { it.inNote })
                    if (isMultiNoteSelection) {
                        add(TagGroup.APPLIED_TO_SOME to filteredTags.filter { it.isPartial })
                    }
                    add(TagGroup.UNAPPLIED to filteredTags.filter { !it.inNote && !it.isPartial })
                }
                groups.forEach { (group, tags) ->
                    if (tags.isNotEmpty()) {
                        val isCollapsed = group in collapsedTagGroups
                        add(
                            TagData(
                                tag = Tag(name = "", id = group.id),
                                inNote = false,
                                group = group,
                                isCollapsed = isCollapsed,
                            )
                        )
                        if (!isCollapsed) addAll(tags)
                    }
                }
            }
        } else {
            filteredTags
        }

        binding.indicatorTagsEmptyText.setText(
            if (query.isNotEmpty() && filteredTags.isEmpty()) {
                R.string.indicator_no_results_found
            } else {
                R.string.indicator_tags_empty
            }
        )
        adapter.submitList(displayedTags)
    }

    private fun setupRecyclerView() {
        binding.recyclerTags.layoutManager = LinearLayoutManager(requireContext())

        adapter = TagsRecyclerAdapter(
            noteId = args.noteId.takeIf { it > 0L },
            showCheckBox = isMultiNoteSelection,
            listener = object : TagsRecyclerListener {
                override fun onItemClick(position: Int) {
                    val tagData = adapter.getItemAtPosition(position)

                    tagData.group?.let { group ->
                        if (adapter.selectedItemIds.isEmpty()) {
                            if (!collapsedTagGroups.add(group)) collapsedTagGroups.remove(group)
                            submitFilteredTags()
                        }
                        return
                    }

                    if (adapter.selectedItemIds.isNotEmpty()) {
                        return adapter.toggleSelectionForItem(tagData.tag.id)
                    }

                    if (isMultiNoteSelection) {
                        model.setTagForNotes(
                            tagData.tag.id,
                            selectedNoteIds,
                            include = !tagData.inNote && !tagData.isPartial,
                        )
                        return
                    }

                    if (args.noteId <= 0L) {
                        return findNavController()
                            .navigateSafely(
                                TagsFragmentDirections.actionTagsToSearch().setTagId(tagData.tag.id)
                            )
                    }

                    if (tagData.inNote) {
                        model.deleteTagFromNote(tagData.tag.id, args.noteId)
                    } else {
                        model.addTagToNote(tagData.tag.id, args.noteId)
                    }
                }

                override fun onLongClick(position: Int): Boolean {
                    if (isMultiNoteSelection) return false
                    if (adapter.selectedItemIds.isNotEmpty()) {
                        return false
                    }

                    val tagData = adapter.getItemAtPosition(position)
                    if (tagData.isGroupHeader) return false

                    viewLifecycleOwner.lifecycleScope.launch {
                        val noteCount = model.getNoteCountByTagId(
                            tagData.tag.id,
                            activityModel.showHiddenNotes,
                        )
                        val noteCountText = resources.getQuantityString(
                            R.plurals.note_count,
                            noteCount,
                            noteCount,
                        )
                        BottomSheet.show(tagData.tag.name, parentFragmentManager, subtitle = noteCountText) {
                            action(R.string.action_rename_tag, R.drawable.ic_pencil) {
                                EditTagDialog.build(tagData.tag).show(parentFragmentManager, null)
                            }
                            action(R.string.action_delete, R.drawable.ic_bin) {
                                confirmDeleteTags(listOf(tagData.tag))
                            }
                            action(R.string.action_select_more, R.drawable.ic_select_more) {
                                adapter.toggleSelectionForItem(tagData.tag.id)
                            }
                        }
                    }

                    return true
                }

                override fun checkTagOnClick(): Boolean =
                    !isMultiNoteSelection && args.noteId > 0L && adapter.selectedItemIds.isEmpty()
            }
        )

        adapter.enableSelection(this@TagsFragment) {
            if (it.isNotEmpty()) {
                toolbar.isVisible = false
                binding.layoutAppBar.toolbarSelection.isVisible = true
                binding.layoutAppBar.toolbarSelection.title = resources.getQuantityString(R.plurals.selected_tags, it.size, it.size)
                return@enableSelection
            }

            binding.layoutAppBar.toolbarSelection.isVisible = false
            toolbar.isVisible = true
        }

        adapter.setOnListChangedListener {
            binding.indicatorTagsEmpty.isVisible = it.isEmpty()
        }

        binding.recyclerTags.adapter = adapter
        postponeEnterTransition()
        binding.recyclerTags.doOnPreDraw { startPostponedEnterTransition() }
    }

    private fun selectSortMethodItem() {
        mainMenu?.findItem(
            when (model.getSortTagsMethod()) {
                SortTagsMethod.TITLE_ASC.name -> R.id.action_sort_tags_name_asc
                SortTagsMethod.TITLE_DESC.name -> R.id.action_sort_tags_name_desc
                SortTagsMethod.CREATION_ASC.name -> R.id.action_sort_tags_created_asc
                SortTagsMethod.CREATION_DESC.name -> R.id.action_sort_tags_created_desc
                else -> R.id.action_sort_tags_name_asc
            }
        )?.isChecked = true
        mainMenu?.findItem(R.id.action_group_tags_by_applied)?.apply {
            isVisible = canCheckTags
            isChecked = groupAppliedTags
        }
    }

    private fun confirmDeleteTags(tags: List<Tag>) {
        if (tags.isEmpty()) return

        BaseDialog.build(requireContext()) {
            setTitle(resources.getQuantityString(R.plurals.delete_tags_confirmation_title, tags.size))
            setMessage(R.string.delete_confirmation_message)
            setPositiveButton(R.string.action_delete) { _, _ ->
                model.delete(*tags.toTypedArray())
            }
            setNegativeButton(R.string.action_cancel, null)
        }.show()
    }

}
