package org.qosp.notes.ui.search

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.TextView
import androidx.appcompat.widget.ListPopupWindow
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import org.qosp.notes.R
import org.qosp.notes.data.model.Tag
import org.qosp.notes.databinding.LayoutSearchTagFilterBinding

data class SearchTagFilterItem(
    val tag: Tag,
    val mode: FilterMode,
)

private object SearchTagFilterDiffCallback : DiffUtil.ItemCallback<SearchTagFilterItem>() {
    override fun areItemsTheSame(oldItem: SearchTagFilterItem, newItem: SearchTagFilterItem) =
        oldItem.tag.id == newItem.tag.id

    override fun areContentsTheSame(oldItem: SearchTagFilterItem, newItem: SearchTagFilterItem) =
        oldItem == newItem
}

class SearchTagFilterAdapter(
    context: Context,
    private val onModeSelected: (Long, FilterMode) -> Unit,
) : ListAdapter<SearchTagFilterItem, SearchTagFilterAdapter.ViewHolder>(SearchTagFilterDiffCallback) {
    private val modes = FilterMode.entries
    private val modeLabels = context.resources.getStringArray(R.array.search_tag_filter_modes).toList()
    private val modePopupWidth = calculateModePopupWidth(context, modeLabels)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = LayoutSearchTagFilterBinding.inflate(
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
        private val binding: LayoutSearchTagFilterBinding,
    ) : RecyclerView.ViewHolder(binding.root) {
        private var tagId: Long = 0L

        init {
            binding.textTagFilterMode.setOnClickListener {
                showModeMenu()
            }
        }

        fun bind(item: SearchTagFilterItem) = with(binding) {
            tagId = item.tag.id
            textViewTagName.text = item.tag.name
            textTagFilterMode.text = modeLabels[modes.indexOf(item.mode)]
        }

        private fun showModeMenu() {
            val context = binding.root.context
            val popup = ListPopupWindow(context).apply {
                anchorView = binding.textTagFilterMode
                setAdapter(ArrayAdapter(context, android.R.layout.simple_list_item_1, modeLabels))
                setContentWidth(modePopupWidth)
                isModal = true
                setOnItemClickListener { _, _, position, _ ->
                    val mode = modes[position]
                    binding.textTagFilterMode.text = modeLabels[position]
                    onModeSelected(tagId, mode)
                    dismiss()
                }
            }
            popup.show()
        }
    }

    private companion object DiffCallback : DiffUtil.ItemCallback<SearchTagFilterItem>() {
        override fun areItemsTheSame(oldItem: SearchTagFilterItem, newItem: SearchTagFilterItem) =
            oldItem.tag.id == newItem.tag.id

        override fun areContentsTheSame(oldItem: SearchTagFilterItem, newItem: SearchTagFilterItem) =
            oldItem == newItem
    }
}

internal fun calculateModePopupWidth(context: Context, labels: List<String>): Int {
    val inflater = LayoutInflater.from(context)
    return labels.maxOfOrNull { label ->
        val itemView = inflater.inflate(android.R.layout.simple_list_item_1, null, false) as TextView
        itemView.layoutParams = ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
        )
        itemView.text = label
        itemView.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )
        itemView.measuredWidth
    } ?: 0
}
