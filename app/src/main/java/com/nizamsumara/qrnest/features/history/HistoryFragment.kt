package com.nizamsumara.qrnest.features.history

import android.os.Bundle
import android.text.format.DateFormat
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.history.HistoryRecord
import com.nizamsumara.qrnest.data.history.HistoryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Date

class HistoryFragment : HistoryScreenFragment(showDetails = false)

class SavedQrDetailsFragment : HistoryScreenFragment(showDetails = true)

abstract class HistoryScreenFragment(private val showDetails: Boolean) : Fragment(R.layout.fragment_history) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val id = if (showDetails) arguments?.getLong(HISTORY_ID) else null
        val nav = findNavController()
        val status = view.findViewById<TextView>(R.id.history_status)
        val content = view.findViewById<LinearLayout>(R.id.history_content)
        val owner = viewLifecycleOwner
        val app = requireContext().applicationContext
        val clearAll = view.findViewById<View>(R.id.history_clear_all)
        view.findViewById<TextView>(R.id.history_heading).setText(
            if (showDetails) R.string.history_details_title else R.string.history_title,
        )
        view.findViewById<View>(R.id.history_back).setOnClickListener { nav.popBackStack() }
        status.setText(R.string.history_loading)

        owner.lifecycleScope.launch {
            val repository = withContext(Dispatchers.IO) {
                runCatching { HistoryRepository.open(app) }.getOrNull()
            }
            if (repository == null) {
                status.setText(R.string.history_unavailable)
                return@launch
            }
            var deleting = false
            fun confirmRemoval(recordId: Long?) {
                if (deleting) return
                val clearing = recordId == null
                MaterialAlertDialogBuilder(requireContext())
                    .setTitle(if (clearing) R.string.history_clear_title else R.string.history_delete_title)
                    .setMessage(if (clearing) R.string.history_clear_message else R.string.history_delete_message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(if (clearing) R.string.history_clear_all else R.string.history_delete) { _, _ ->
                        deleting = true
                        owner.lifecycleScope.launch {
                            val success = withContext(Dispatchers.IO + NonCancellable) {
                                runCatching {
                                    if (recordId == null) repository.clear() else repository.delete(recordId)
                                }.isSuccess
                            }
                            deleting = false
                            if (!success) {
                                Snackbar.make(view, R.string.history_delete_failed, Snackbar.LENGTH_LONG).show()
                            } else if (!clearing && nav.currentDestination?.id == R.id.history_details_fragment) {
                                nav.popBackStack()
                            }
                        }
                    }.show()
            }
            clearAll.setOnClickListener { confirmRemoval(null) }
            var previews: Job? = null
            repository.observeHistory().observe(owner) { records ->
                previews?.cancel()
                content.removeAllViews()
                val selected = if (showDetails) records.filter { it.id == id } else records
                clearAll.isVisible = !showDetails && records.isNotEmpty()
                status.isVisible = selected.isEmpty()
                status.setText(if (showDetails) R.string.history_record_unavailable else R.string.history_empty)
                val rows = selected.map { record ->
                    val row = layoutInflater.inflate(
                        if (showDetails) R.layout.item_history_details else R.layout.item_history_record,
                        content, false,
                    )
                    bindHeader(row, record, showUpdated = showDetails)
                    if (!showDetails) {
                        row.findViewById<TextView>(R.id.history_record_summary).setText(record.summaryLabel)
                        row.isFocusable = true
                        row.setOnClickListener {
                            if (nav.currentDestination?.id == R.id.history_fragment) {
                                nav.navigate(R.id.action_history_to_details, Bundle().apply {
                                    putLong(HISTORY_ID, record.id)
                                })
                            }
                        }
                    } else {
                        row.findViewById<TextView>(R.id.history_original_content).text = record.originalDetails(requireContext())
                        row.findViewById<TextView>(R.id.history_appearance).text = record.appearanceDetails(requireContext())
                        row.findViewById<View>(R.id.history_edit_record).apply {
                            isEnabled = record.historyType != null
                            setOnClickListener {
                                if (!deleting && owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
                                    nav.currentDestination?.id == R.id.history_details_fragment
                                ) {
                                    nav.navigate(R.id.action_history_details_to_edit, Bundle().apply {
                                        putLong(HISTORY_ID, record.id)
                                    })
                                }
                            }
                        }
                        row.findViewById<View>(R.id.history_delete_record).setOnClickListener { confirmRemoval(record.id) }
                    }
                    content.addView(row)
                    record to row
                }
                previews = owner.lifecycleScope.launch {
                    for ((record, row) in rows) {
                        val bitmap = withContext(Dispatchers.IO) {
                            record.renderHistoryPreview(app, repository, thumbnail = !showDetails)
                        }
                        row.findViewById<ImageView>(R.id.history_qr).apply {
                            if (bitmap != null) {
                                setImageBitmap(bitmap)
                            } else {
                                contentDescription = getString(R.string.history_preview_unavailable)
                                row.findViewById<TextView>(R.id.history_record_summary)
                                    ?.setText(R.string.history_preview_unavailable)
                            }
                        }
                        row.findViewById<TextView>(R.id.history_preview_status)?.apply {
                            isVisible = bitmap == null
                            setText(R.string.history_preview_unavailable)
                        }
                    }
                }
            }
        }
    }

    private fun bindHeader(row: View, record: HistoryRecord, showUpdated: Boolean) {
        val context = row.context
        val type = record.historyType
        row.findViewById<TextView>(R.id.history_record_type).apply {
            setText(type?.labelRes ?: R.string.history_unknown_type)
            setCompoundDrawablesRelativeWithIntrinsicBounds(type?.iconRes ?: 0, 0, 0, 0)
        }
        fun formatTime(time: Long): String {
            val date = Date(time)
            return "${DateFormat.getDateFormat(context).format(date)} ${DateFormat.getTimeFormat(context).format(date)}"
        }
        row.findViewById<TextView>(R.id.history_record_date).text = buildString {
            if (record.createdAt > 0) append(getString(R.string.history_record_created, formatTime(record.createdAt)))
            if (showUpdated && record.updatedAt > record.createdAt) {
                if (isNotEmpty()) appendLine()
                append(getString(R.string.history_record_updated, formatTime(record.updatedAt)))
            }
        }
    }

}
