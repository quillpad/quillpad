package org.qosp.notes.ui.sync.nextcloud

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import org.koin.androidx.viewmodel.ext.android.activityViewModel
import org.qosp.notes.R
import org.qosp.notes.data.sync.nextcloud.BackendValidationResult
import org.qosp.notes.data.sync.nextcloud.BackendValidationResult.CertificateError
import org.qosp.notes.data.sync.nextcloud.BackendValidationResult.Incompatible
import org.qosp.notes.data.sync.nextcloud.BackendValidationResult.InvalidConfig
import org.qosp.notes.data.sync.nextcloud.BackendValidationResult.Success
import org.qosp.notes.databinding.DialogNextcloudAccountBinding
import org.qosp.notes.ui.common.BaseDialog
import org.qosp.notes.ui.common.setButton
import org.qosp.notes.ui.utils.requestFocusAndKeyboard

class NextcloudAccountDialog : BaseDialog<DialogNextcloudAccountBinding>() {
    private val model: NextcloudViewModel by activityViewModel()

    private var username = ""
    private var password = ""

    private var pendingPermissionResult: ((Boolean) -> Unit)? = null
    private val localNetworkPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingPermissionResult?.invoke(granted)
            pendingPermissionResult = null
        }

    override fun createBinding(inflater: LayoutInflater) = DialogNextcloudAccountBinding.inflate(layoutInflater)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        dialog.setTitle(getString(R.string.preferences_nextcloud_account))

        lifecycleScope.launch {
            username = model.username.first()
            password = model.password.first()

            if (username.isNotBlank() && password.isNotBlank()) {
                binding.editTextUsername.setText(username)
                binding.editTextPassword.setText(password)
            }
        }

        dialog.setButton(AlertDialog.BUTTON_POSITIVE, getString(R.string.action_save), this@NextcloudAccountDialog) {
            username = binding.editTextUsername.text.toString()
            password = binding.editTextPassword.text.toString()

            if (username.isBlank() or password.isBlank()) {
                Toast.makeText(
                    requireContext(),
                    getString(R.string.message_credentials_cannot_be_blank),
                    Toast.LENGTH_SHORT
                ).show()
                return@setButton
            }

            Toast.makeText(requireContext(), getString(R.string.indicator_connecting), Toast.LENGTH_LONG).show()

            lifecycleScope.launch { authenticate(mayAskForLocalNetwork = true) }
        }

        binding.editTextUsername.requestFocusAndKeyboard()
    }

    private suspend fun authenticate(mayAskForLocalNetwork: Boolean) {
        val result = model.authenticate(username, password)

        if (result is BackendValidationResult.ConnectionError && mayAskForLocalNetwork && needsLocalNetworkPermission()) {
            // Android 17+ blocks traffic to the local network without this permission, which looks like
            // a plain connection failure. Ask for it and retry once.
            val granted = suspendCancellableCoroutine { cont ->
                pendingPermissionResult = { cont.resume(it) }
                localNetworkPermission.launch(LOCAL_NETWORK_PERMISSION)
            }
            if (granted) return authenticate(mayAskForLocalNetwork = false)
            Toast.makeText(requireContext(), R.string.message_local_network_permission_denied, Toast.LENGTH_LONG).show()
            return
        }

        if (result is BackendValidationResult.ConnectionError) {
            // Toasts get cut off, so show the full reason (exception type and message) in a dialog.
            val base = getString(R.string.message_server_connection_failed)
            val message = result.detail
                ?.let { getString(R.string.message_server_connection_failed_detail, base, it) }
                ?: base
            AlertDialog.Builder(requireContext())
                .setMessage(message)
                .setPositiveButton(android.R.string.ok, null)
                .show()
            return
        }

        val messageResId = when (result) {
            Incompatible -> R.string.message_server_not_compatible
            Success -> R.string.message_logged_in_successfully
            InvalidConfig -> R.string.message_invalid_credentials
            CertificateError -> R.string.message_certificates_invalid
            BackendValidationResult.NotesNotInstalled -> R.string.message_notes_not_installed
            is BackendValidationResult.ConnectionError -> R.string.message_server_connection_failed
            BackendValidationResult.UnexpectedError -> R.string.message_something_went_wrong
        }
        Toast.makeText(requireContext(), getString(messageResId), Toast.LENGTH_LONG).show()
        if (result == Success) dismiss()
    }

    private fun needsLocalNetworkPermission() =
        Build.VERSION.SDK_INT >= LOCAL_NETWORK_MIN_SDK &&
            ContextCompat.checkSelfPermission(requireContext(), LOCAL_NETWORK_PERMISSION) !=
            PackageManager.PERMISSION_GRANTED

    companion object {
        // Literal values so this compiles regardless of the SDK platform in use.
        private const val LOCAL_NETWORK_MIN_SDK = 37
        private const val LOCAL_NETWORK_PERMISSION = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
