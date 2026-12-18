package org.qosp.notes.ui.search

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import org.qosp.notes.databinding.LayoutSearchNotebookFilterBinding

data class SearchNotebookFilterItem(
    val notebookId: Long?,
    val name: String,
    val included: Boolean,
    val canBeUnchecked: Boolean,
)

private object SearchNotebookFilterDiffCallback : DiffUtil.ItemCallback<SearchNotebookFilterItem>() {
    override fun areItemsTheSame(
        oldItem: SearchNotebookFilterItem,
        newItem: SearchNotebookFilterItem,
    ) = oldItem.notebookId == newItem.notebookId

    override fun areContentsTheSame(
        oldItem: SearchNotebookFilterItem,
        newItem: SearchNotebookFilterItem,
    ) = oldItem == newItem
}

class SearchNotebookFilterAdapter(
    private val onIncludedChanged: (Long?, Boolean) -> Boolean,
) : ListAdapter<SearchNotebookFilterItem, SearchNotebookFilterAdapter.ViewHolder>(
    SearchNotebookFilterDiffCallback
) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = LayoutSearchNotebookFilterBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    inner class ViewHolder(
        private val binding: LayoutSearchNotebookFilterBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        private var notebookId: Long? = null

        init {
            binding.checkboxIncludeNotebook.setOnCheckedChangeListener { _, checked ->
                if (!onIncludedChanged(notebookId, checked)) {
                    updateCheckedState(!checked)
                }
            }
        }

        fun bind(item: SearchNotebookFilterItem) = with(binding.checkboxIncludeNotebook) {
            notebookId = item.notebookId
            text = item.name
            isEnabled = !item.included || item.canBeUnchecked
            updateCheckedState(item.included)
        }

        private fun updateCheckedState(isChecked: Boolean) {
            binding.checkboxIncludeNotebook.apply {
                setOnCheckedChangeListener(null)
                this.isChecked = isChecked
                setOnCheckedChangeListener { _, checked ->
                    if (!onIncludedChanged(notebookId, checked)) {
                        updateCheckedState(!checked)
                    }
                }
            }
        }
    }
}
