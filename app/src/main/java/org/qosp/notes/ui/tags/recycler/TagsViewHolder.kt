package org.qosp.notes.ui.tags.recycler

import android.content.Context
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import org.qosp.notes.R
import org.qosp.notes.databinding.LayoutTagBinding
import org.qosp.notes.ui.common.recycler.SelectableViewHolder
import org.qosp.notes.ui.tags.TagData
import org.qosp.notes.ui.utils.dp

class TagsViewHolder(
    private val context: Context,
    private val binding: LayoutTagBinding,
    listener: TagsRecyclerListener?,
    private val noteId: Long?,
    private val showCheckBox: Boolean,
) : RecyclerView.ViewHolder(binding.root), SelectableViewHolder {
    private val regularCheckBoxButton = binding.checkBox.buttonDrawable
    private val partialCheckBoxButton =
        AppCompatResources.getDrawable(context, R.drawable.ic_box_indeterminate)
    private var isGroupHeader = false

    init {
        if (listener != null) {
            itemView.setOnLongClickListener {
                if (isGroupHeader) true else listener.onLongClick(bindingAdapterPosition)
            }

            itemView.setOnClickListener {
                if (!isGroupHeader && listener.checkTagOnClick()) {
                    binding.checkBox.isChecked = !binding.checkBox.isChecked
                }
                listener.onItemClick(bindingAdapterPosition)
            }
        }

        binding.checkBox.isClickable = false
    }

    private fun setName(name: String) {
        binding.textViewTagName.text = name
    }

    fun bind(data: TagData) = with(binding) {
        isGroupHeader = data.isGroupHeader
        textTagGroupHeader.isVisible = isGroupHeader
        textViewTagName.isVisible = !isGroupHeader
        if (isGroupHeader) {
            textTagGroupHeader.setText(data.group!!.label)
            textTagGroupHeader.setCompoundDrawablesRelativeWithIntrinsicBounds(
                0,
                0,
                if (data.isCollapsed) R.drawable.ic_down else R.drawable.ic_up,
                0,
            )
            imageView.isVisible = false
            checkBox.isVisible = false
            return
        }

        setName(data.tag.name)
        imageView.isVisible = noteId == null && !showCheckBox
        checkBox.isChecked = data.inNote
        checkBox.buttonDrawable =
            if (showCheckBox && data.isPartial) partialCheckBoxButton else regularCheckBoxButton
        checkBox.translationX = if (showCheckBox && data.isPartial) 4.dp(context).toFloat() else 0f
        checkBox.isVisible = noteId != null || showCheckBox
    }

    fun runPayloads(tagData: TagData, payloads: List<TagsRecyclerAdapter.Payload>) {
        payloads.forEach {
            when (it) {
                TagsRecyclerAdapter.Payload.NameChanged -> setName(tagData.tag.name)
            }
        }
    }

    override fun onSelectedStatusChanged(isSelected: Boolean) {
        binding.root.isSelected = isSelected
    }
}
