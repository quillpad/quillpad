package org.qosp.notes.ui.search

import android.content.Context
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.checkbox.MaterialCheckBox
import org.qosp.notes.R
import org.qosp.notes.data.model.Tag
import org.qosp.notes.databinding.LayoutSearchTagFilterBinding
import org.qosp.notes.ui.utils.requestFocusAndKeyboard
import org.qosp.notes.ui.utils.views.ExtendedEditText

enum class SearchFilterSection(val title: Int) {
    SEARCH_IN(R.string.search_filter_search_in),
    NOTEBOOKS(R.string.search_filter_notebooks),
    STATUS(R.string.search_filter_status),
    TAGS(R.string.nav_tags),
    TYPE(R.string.search_filter_type),
}

sealed interface SearchFilterToggle {
    data class SearchIn(val option: SearchInOption) : SearchFilterToggle
    data class Status(val status: NoteStatus) : SearchFilterToggle
    data class Notebook(val id: Long?) : SearchFilterToggle
}

sealed interface SearchFilterRow {
    val key: String

    data class Header(
        val section: SearchFilterSection,
        val expanded: Boolean,
    ) : SearchFilterRow {
        override val key = "header:${section.name}"
    }

    data class Toggle(
        val title: String,
        val checked: Boolean,
        val enabled: Boolean,
        val action: SearchFilterToggle,
    ) : SearchFilterRow {
        override val key = when (val toggle = action) {
            is SearchFilterToggle.SearchIn -> "search-in:${toggle.option.name}"
            is SearchFilterToggle.Status -> "status:${toggle.status.name}"
            is SearchFilterToggle.Notebook -> "notebook:${toggle.id ?: "none"}"
        }
    }

    data class TagSearch(val query: String) : SearchFilterRow {
        override val key = "tag-search"
    }

    data class TagBulkMode(val label: String) : SearchFilterRow {
        override val key = "tag-bulk-mode"
    }

    data class TagFilter(
        val tag: Tag,
        val mode: FilterMode,
    ) : SearchFilterRow {
        override val key = "tag:${tag.id}"
    }

    data class TypeSelector(val label: String) : SearchFilterRow {
        override val key = "type-selector"
    }
}

class SearchFilterDialogAdapter(
    private val modeLabels: List<String>,
    private val onSectionClick: (SearchFilterSection) -> Unit,
    private val onToggle: (SearchFilterToggle, Boolean) -> Boolean,
    private val onTagSearch: (String) -> Unit,
    private val onTagModeClick: (Long, View) -> Unit,
    private val onTagBulkModeClick: (View) -> Unit,
    private val onTypeClick: (View) -> Unit,
) : ListAdapter<SearchFilterRow, RecyclerView.ViewHolder>(DiffCallback) {
    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is SearchFilterRow.Header -> HEADER
        is SearchFilterRow.Toggle -> TOGGLE
        is SearchFilterRow.TagSearch -> TAG_SEARCH
        is SearchFilterRow.TagBulkMode -> TAG_BULK_MODE
        is SearchFilterRow.TagFilter -> TAG_FILTER
        is SearchFilterRow.TypeSelector -> TYPE_SELECTOR
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            HEADER -> HeaderViewHolder(
                inflater.inflate(R.layout.layout_search_filter_header, parent, false),
                onSectionClick,
            )

            TOGGLE -> ToggleViewHolder(parent.context, onToggle)
            TAG_SEARCH -> TagSearchViewHolder(parent.context, onTagSearch)
            TAG_BULK_MODE -> TagBulkModeViewHolder(parent.context, onTagBulkModeClick)
            TAG_FILTER -> TagFilterViewHolder(
                LayoutSearchTagFilterBinding.inflate(inflater, parent, false),
                modeLabels,
                onTagModeClick,
            )

            TYPE_SELECTOR -> TypeSelectorViewHolder(parent.context, onTypeClick)
            else -> error("Unknown search filter row type: $viewType")
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val row = getItem(position)) {
            is SearchFilterRow.Header -> (holder as HeaderViewHolder).bind(row)
            is SearchFilterRow.Toggle -> (holder as ToggleViewHolder).bind(row)
            is SearchFilterRow.TagSearch -> (holder as TagSearchViewHolder).bind(row)
            is SearchFilterRow.TagBulkMode -> (holder as TagBulkModeViewHolder).bind(row)
            is SearchFilterRow.TagFilter -> (holder as TagFilterViewHolder).bind(row)
            is SearchFilterRow.TypeSelector -> (holder as TypeSelectorViewHolder).bind(row)
        }
    }

    fun headerPosition(section: SearchFilterSection): Int =
        currentList.indexOfFirst { it is SearchFilterRow.Header && it.section == section }

    private class HeaderViewHolder(
        itemView: View,
        private val onClick: (SearchFilterSection) -> Unit,
    ) : RecyclerView.ViewHolder(itemView) {
        private val header = itemView as TextView
        private var section: SearchFilterSection? = null

        init {
            header.setOnClickListener { section?.let(onClick) }
        }

        fun bind(row: SearchFilterRow.Header) {
            section = row.section
            header.setText(row.section.title)
            header.setCompoundDrawablesRelativeWithIntrinsicBounds(
                0,
                0,
                if (row.expanded) R.drawable.ic_up else R.drawable.ic_down,
                0,
            )
        }
    }

    private class ToggleViewHolder(
        context: Context,
        private val onToggle: (SearchFilterToggle, Boolean) -> Boolean,
    ) : RecyclerView.ViewHolder(
        MaterialCheckBox(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                val margin = context.dp(24)
                marginStart = margin
                marginEnd = margin
            }
            minHeight = context.dp(48)
        }
    ) {
        private val checkBox = itemView as MaterialCheckBox
        private var action: SearchFilterToggle? = null

        init {
            checkBox.setOnCheckedChangeListener { _, checked ->
                action?.let { if (!onToggle(it, checked)) bindChecked(!checked) }
            }
        }

        fun bind(row: SearchFilterRow.Toggle) {
            action = row.action
            checkBox.setOnCheckedChangeListener(null)
            checkBox.text = row.title
            checkBox.isEnabled = row.enabled
            checkBox.setOnCheckedChangeListener { _, checked ->
                action?.let { if (!onToggle(it, checked)) bindChecked(!checked) }
            }
            bindChecked(row.checked)
        }

        private fun bindChecked(checked: Boolean) {
            checkBox.setOnCheckedChangeListener(null)
            checkBox.isChecked = checked
            checkBox.setOnCheckedChangeListener { _, value ->
                action?.let { if (!onToggle(it, value)) bindChecked(!value) }
            }
        }
    }

    private class TagSearchViewHolder(
        context: Context,
        onSearch: (String) -> Unit,
    ) : RecyclerView.ViewHolder(
        ExtendedEditText(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply {
                val margin = context.dp(24)
                marginStart = margin
                marginEnd = margin
            }
            hint = context.getString(R.string.search_hint)
            inputType = InputType.TYPE_CLASS_TEXT
            isSingleLine = true
            enableClearButton()
        }
    ) {
        private val editText = itemView as ExtendedEditText
        private var boundQuery = ""

        init {
            editText.setOnClickListener { editText.requestFocusAndKeyboard(moveCaretToEnd = false) }
            editText.doAfterTextChanged {
                val query = it?.toString().orEmpty()
                if (query != boundQuery) {
                    boundQuery = query
                    onSearch(query)
                }
            }
        }

        fun bind(row: SearchFilterRow.TagSearch) {
            boundQuery = row.query
            if (editText.text?.toString() != row.query) {
                editText.setText(row.query)
                editText.setSelection(row.query.length)
            }
        }
    }

    private class TagBulkModeViewHolder(
        context: Context,
        onClick: (View) -> Unit,
    ) : RecyclerView.ViewHolder(createBulkModeView(context)) {
        private val mode = (itemView as LinearLayout).getChildAt(1) as AppCompatTextView

        init {
            mode.setOnClickListener { onClick(mode) }
        }

        fun bind(row: SearchFilterRow.TagBulkMode) {
            mode.text = row.label
        }
    }

    private class TagFilterViewHolder(
        private val binding: LayoutSearchTagFilterBinding,
        private val modeLabels: List<String>,
        private val onModeClick: (Long, View) -> Unit,
    ) : RecyclerView.ViewHolder(binding.root) {
        private var tagId = 0L

        init {
            binding.textTagFilterMode.setOnClickListener {
                onModeClick(tagId, binding.textTagFilterMode)
            }
        }

        fun bind(row: SearchFilterRow.TagFilter) {
            tagId = row.tag.id
            binding.textViewTagName.text = row.tag.name
            binding.textTagFilterMode.text = modeLabels[FilterMode.entries.indexOf(row.mode)]
        }
    }

    private class TypeSelectorViewHolder(
        context: Context,
        onClick: (View) -> Unit,
    ) : RecyclerView.ViewHolder(createTypeSelectorView(context)) {
        private val selector = (itemView as LinearLayout).getChildAt(1) as AppCompatTextView

        init {
            selector.setOnClickListener { onClick(selector) }
        }

        fun bind(row: SearchFilterRow.TypeSelector) {
            selector.text = row.label
        }
    }

    private object DiffCallback : DiffUtil.ItemCallback<SearchFilterRow>() {
        override fun areItemsTheSame(oldItem: SearchFilterRow, newItem: SearchFilterRow) =
            oldItem.key == newItem.key

        override fun areContentsTheSame(oldItem: SearchFilterRow, newItem: SearchFilterRow) =
            oldItem == newItem
    }

    private companion object {
        const val HEADER = 0
        const val TOGGLE = 1
        const val TAG_SEARCH = 2
        const val TAG_BULK_MODE = 3
        const val TAG_FILTER = 4
        const val TYPE_SELECTOR = 5

        fun selectableBackground(context: Context) = TypedValue().let { value ->
            context.theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
            ContextCompat.getDrawable(context, value.resourceId)
        }

        fun createBulkModeView(context: Context): View = LinearLayout(context).apply {
            layoutParams = RecyclerView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
            )
            gravity = Gravity.CENTER_VERTICAL
            orientation = LinearLayout.HORIZONTAL
            setPadding(context.dp(24), 0, context.dp(16), 0)

            addView(TextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
                setText(R.string.search_filter_set_all)
            })
            addView(AppCompatTextView(context).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    context.dp(48),
                )
                background = selectableBackground(context)
                isClickable = true
                isFocusable = true
                gravity = Gravity.CENTER_VERTICAL
                setPadding(context.dp(4), 0, context.dp(12), 0)
                setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_down, 0)
                compoundDrawablePadding = context.dp(4)
            })
        }

        fun createTypeSelectorView(context: Context): View =
            LinearLayout(context).apply {
                layoutParams = RecyclerView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                )
                gravity = Gravity.CENTER_VERTICAL
                orientation = LinearLayout.HORIZONTAL
                val margin = context.dp(24)
                setPadding(margin, 0, margin, 0)

                addView(TextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    setText(R.string.search_filter_note_type)
                })
                addView(AppCompatTextView(context).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        context.dp(48),
                    )
                    background = selectableBackground(context)
                    isClickable = true
                    isFocusable = true
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(context.dp(8), 0, context.dp(12), 0)
                    setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_down, 0)
                    compoundDrawablePadding = context.dp(4)
                })
            }
    }
}

private fun Context.dp(value: Int): Int =
    (value * resources.displayMetrics.density + 0.5f).toInt()
