package org.qosp.notes.ui.tags

import android.os.Bundle
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.addCallback
import androidx.appcompat.widget.Toolbar
import androidx.core.view.doOnPreDraw
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.navigation.fragment.findNavController
import androidx.navigation.fragment.navArgs
import androidx.recyclerview.widget.LinearLayoutManager
import kotlinx.coroutines.flow.map
import org.koin.androidx.viewmodel.ext.android.viewModel
import org.qosp.notes.R
import org.qosp.notes.databinding.FragmentTagsBinding
import org.qosp.notes.preferences.SortTagsMethod
import org.qosp.notes.ui.common.BaseFragment
import org.qosp.notes.ui.common.recycler.onBackPressedHandler
import org.qosp.notes.ui.tags.dialog.EditTagDialog
import org.qosp.notes.ui.tags.recycler.TagsRecyclerAdapter
import org.qosp.notes.ui.tags.recycler.TagsRecyclerListener
import org.qosp.notes.ui.utils.collect
import org.qosp.notes.ui.utils.hideKeyboard
import org.qosp.notes.ui.utils.liftAppBarOnScroll
import org.qosp.notes.ui.utils.navigateSafely
import org.qosp.notes.ui.utils.showKeyboard
import org.qosp.notes.ui.utils.viewBinding
import org.qosp.notes.ui.utils.views.BottomSheet

class TagsFragment : BaseFragment(R.layout.fragment_tags) {
    private val binding by viewBinding(FragmentTagsBinding::bind)
    val model: TagsViewModel by viewModel()

    protected var mainMenu: Menu? = null

    private val args: TagsFragmentArgs by navArgs()

    private lateinit var adapter: TagsRecyclerAdapter
    private var allTags: List<TagData> = emptyList()
    private var hideSearchOnBack: OnBackPressedCallback? = null

    override val toolbar: Toolbar
        get() = binding.layoutAppBar.toolbar
    override val toolbarTitle: String
        get() = getString(R.string.nav_tags)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        setupRecyclerView()

        hideSearchOnBack = requireActivity().onBackPressedDispatcher.addCallback(
            viewLifecycleOwner,
            enabled = false
        ) {
            binding.editTextTagSearch.apply {
                hideKeyboard()
                text?.clear()
                clearFocus()
                isVisible = false
            }
            hideSearchOnBack?.isEnabled = false
        }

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
                    R.id.action_delete_selected -> model.delete(
                        *adapter.getSelectedItems().map { it.tag }
                            .toTypedArray()
                    )
                    R.id.action_select_all -> adapter.selectAll()
                }
                true
            }
        }

        binding.layoutAppBar.toolbarSelection.apply {
            setOnMenuItemClickListener {

                true
            }
        }

    }

    @Deprecated("Deprecated in Java")
    override fun onCreateOptionsMenu(menu: Menu, inflater: MenuInflater) {
        inflater.inflate(R.menu.tags, menu)
        mainMenu = menu
        selectSortMethodItem()
    }

    @Deprecated("Deprecated in Java")
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            R.id.action_search_tags -> showTagSearch()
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

    private fun showTagSearch() {
        binding.editTextTagSearch.apply {
            isVisible = true
            requestFocus()
            selectAll()
            showKeyboard()
        }
        updateSearchBackCallback()
    }

    override fun onDestroyView() {
        adapter.listener = null
        hideSearchOnBack = null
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

        // Displaying the tags.
        sortedTagsList.collect(viewLifecycleOwner) {
            allTags = it
            submitFilteredTags()
        }
    }

    private fun submitFilteredTags() {
        val query = binding.editTextTagSearch.text?.toString()?.trim().orEmpty()
        val filteredTags = allTags.filter {
            it.tag.name.contains(query, ignoreCase = true)
        }

        binding.indicatorTagsEmptyText.setText(
            if (query.isNotEmpty() && filteredTags.isEmpty()) {
                R.string.indicator_no_results_found
            } else {
                R.string.indicator_tags_empty
            }
        )
        adapter.submitList(filteredTags)
    }

    private fun setupRecyclerView() {
        binding.recyclerTags.layoutManager = LinearLayoutManager(requireContext())

        adapter = TagsRecyclerAdapter(
            noteId = args.noteId.takeIf { it > 0L },
            object : TagsRecyclerListener {
                override fun onItemClick(position: Int) {
                    val tagData = adapter.getItemAtPosition(position)

                    if (adapter.selectedItemIds.isNotEmpty()) {
                        return adapter.toggleSelectionForItem(tagData.tag.id)
                    }

                    if (args.noteId <= 0L) {
                        return findNavController()
                            .navigateSafely(
                                TagsFragmentDirections.actionTagsToSearch().setSearchQuery(tagData.tag.name)
                            )
                    }

                    if (tagData.inNote) {
                        model.deleteTagFromNote(tagData.tag.id, args.noteId)
                    } else {
                        model.addTagToNote(tagData.tag.id, args.noteId)
                    }
                }

                override fun onLongClick(position: Int): Boolean {
                    if (adapter.selectedItemIds.isNotEmpty()) {
                        return false
                    }

                    val tagData = adapter.getItemAtPosition(position)

                    BottomSheet.show(tagData.tag.name, parentFragmentManager) {
                        action(R.string.action_rename_tag, R.drawable.ic_pencil) {
                            EditTagDialog.build(tagData.tag).show(parentFragmentManager, null)
                        }
                        action(R.string.action_delete, R.drawable.ic_bin) {
                            model.delete(tagData.tag)
                        }
                        action(R.string.action_select_more, R.drawable.ic_select_more) {
                            adapter.toggleSelectionForItem(tagData.tag.id)
                        }
                    }

                    return true
                }

                override fun checkTagOnClick(): Boolean = (args.noteId > 0L) && adapter.selectedItemIds.isEmpty()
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
    }

}
