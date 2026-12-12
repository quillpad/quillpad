package org.qosp.notes.ui.common

import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.annotation.LayoutRes
import androidx.appcompat.widget.Toolbar
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.setFragmentResult
import androidx.lifecycle.lifecycleScope
import androidx.navigation.ui.setupActionBarWithNavController
import com.google.android.material.transition.MaterialSharedAxis
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import org.qosp.notes.R
import org.qosp.notes.data.model.Note
import org.qosp.notes.ui.ActivityViewModel
import org.qosp.notes.ui.MainActivity
import org.qosp.notes.ui.utils.ExportMarkdownContract
import org.qosp.notes.ui.utils.ExportNotesContract
import org.qosp.notes.ui.utils.markdownFileName
import org.qosp.notes.ui.utils.writeNoteAsMarkdown

const val FRAGMENT_MESSAGE = "FRAGMENT_MESSAGE"

open class BaseFragment(@LayoutRes resId: Int) : Fragment(resId) {

    protected open val hasMenu: Boolean = true
    protected open val hasDefaultAnimation: Boolean = true

    protected val TAG = this::class.simpleName ?: "Quillpad"

    val activityModel: ActivityViewModel by activityViewModel()
    protected open val toolbar: Toolbar? = null
    protected open val toolbarTitle: String = ""

    protected val exportNotesLauncher = registerForActivityResult(ExportNotesContract) { uri ->
        if (uri == null) return@registerForActivityResult
        (activity as MainActivity).startBackup(uri)
    }

    private val exportMarkdownLauncher = registerForActivityResult(ExportMarkdownContract) { uri ->
        val noteId = activityModel.noteToExportAsMarkdown
        activityModel.noteToExportAsMarkdown = null
        if (uri == null || noteId == null) return@registerForActivityResult

        val context = requireContext().applicationContext
        lifecycleScope.launch {
            // Read the note again so that the file has the latest saved changes.
            val result = runCatching {
                val note = activityModel.getNote(noteId) ?: error("Note $noteId not found")
                writeNoteAsMarkdown(context, note, uri)
            }
            val message = result.fold(
                onSuccess = { R.string.indicator_note_exported },
                onFailure = { R.string.message_note_export_failed },
            )
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    protected fun exportNoteAsMarkdown(note: Note) {
        activityModel.noteToExportAsMarkdown = note.id
        exportMarkdownLauncher.launch(note.markdownFileName(getString(R.string.indicator_untitled)))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setHasOptionsMenu(hasMenu)
        if (hasDefaultAnimation) {
            enterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, true).apply { duration = 300L }
            reenterTransition = MaterialSharedAxis(MaterialSharedAxis.Z, true).apply { duration = 300L }
            exitTransition = MaterialSharedAxis(MaterialSharedAxis.Z, false).apply { duration = 300L }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        setupToolbar()
    }

    protected open fun setupToolbar() {
        (activity as MainActivity).apply {
            setSupportActionBar(toolbar)
            setupActionBarWithNavController(navController, appBarConfiguration)
            supportActionBar?.title = toolbarTitle
        }
    }

    protected fun sendMessage(message: String) {
        setFragmentResult(FRAGMENT_MESSAGE, bundleOf(FRAGMENT_MESSAGE to message))
    }
}
