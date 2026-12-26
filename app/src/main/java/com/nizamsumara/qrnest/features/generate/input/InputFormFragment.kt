package com.nizamsumara.qrnest.features.generate.input

import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.os.BundleCompat
import androidx.core.view.WindowCompat
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.google.android.material.checkbox.MaterialCheckBox
import com.google.android.material.snackbar.Snackbar
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import com.nizamsumara.qrnest.R
import com.nizamsumara.qrnest.data.history.HistoryRepository
import com.nizamsumara.qrnest.features.history.HISTORY_ID
import com.nizamsumara.qrnest.features.history.restoreForEditing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.nizamsumara.qrnest.data.models.QrType
import kotlinx.coroutines.launch

class InputFormFragment : Fragment(R.layout.fragment_input_form) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val navController = findNavController()
        val historyId = arguments?.getLong(HISTORY_ID)?.takeIf { it > 0 }
        if (historyId == null) {
            val type = requireNotNull(
                BundleCompat.getSerializable(requireArguments(), QrType.NAV_ARGUMENT, QrType::class.java)
            )
            val draft = ViewModelProvider(navController.getBackStackEntry(R.id.choose_qr_type_fragment))
                .get(InputFormViewModel::class.java)
            draft.open(type)
            bindForm(view, type, draft)
            return
        }

        val draft = ViewModelProvider(navController.getBackStackEntry(R.id.history_edit_form))
            .get(InputFormViewModel::class.java)
        val existing = draft.historyEdit
        if (existing != null) {
            bindForm(view, existing.type, draft)
            return
        }
        view.findViewById<View>(R.id.input_form_back).setOnClickListener { navController.popBackStack() }
        view.findViewById<TextView>(R.id.input_form_title).setText(R.string.history_loading)
        view.findViewById<View>(R.id.input_form_generate).isEnabled = false
        val app = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val edit = withContext(Dispatchers.IO) {
                runCatching {
                    val repository = HistoryRepository.open(app)
                    repository.get(historyId)?.restoreForEditing(app, repository)
                }.getOrNull()
            }
            if (edit == null) {
                view.findViewById<TextView>(R.id.input_form_title).setText(R.string.history_record_unavailable)
                return@launch
            }
            draft.restore(edit)
            bindForm(view, edit.type, draft)
        }
    }

    private fun bindForm(view: View, type: QrType, draft: InputFormViewModel) {
        val navController = findNavController()
        val historyEdit = draft.historyEdit != null
        val formDestination = if (historyEdit) R.id.history_edit_form else R.id.input_form_fragment

        view.findViewById<View>(R.id.input_form_back).setOnClickListener {
            navController.popBackStack()
        }
        view.findViewById<TextView>(R.id.input_form_title).text = when (type) {
            QrType.WEBSITE -> getString(R.string.form_website_title)
            else -> getString(R.string.form_type_title, getString(type.labelRes))
        }
        view.findViewById<TextView>(R.id.input_form_subtitle).setText(
            when (type) {
                QrType.TEXT -> R.string.form_text_subtitle
                QrType.NUMBER -> R.string.form_number_subtitle
                QrType.WEBSITE -> R.string.form_website_subtitle
                QrType.PHONE -> R.string.form_phone_subtitle
                QrType.CONTACT -> R.string.form_contact_subtitle
                QrType.EMAIL -> R.string.form_email_subtitle
                QrType.SMS -> R.string.form_sms_subtitle
                QrType.WIFI -> R.string.form_wifi_subtitle
                QrType.LOCATION -> R.string.form_location_subtitle
            }
        )
        view.findViewById<TextView>(R.id.input_form_qr_type).apply {
            text = getString(R.string.form_type_badge, getString(type.labelRes))
            val size = resources.getDimensionPixelSize(R.dimen.form_type_badge_icon_size)
            val icon = AppCompatResources.getDrawable(context, type.iconRes)?.apply { setBounds(0, 0, size, size) }
            setCompoundDrawablesRelative(icon, null, null, null)
        }

        val stack = view.findViewById<LinearLayout>(R.id.input_form_fields)
        val generate = view.findViewById<View>(R.id.input_form_generate)
        var generating = false
        val websiteStatus = view.findViewById<TextView>(R.id.input_form_website_status)
        val fields = type.inputFields().associateWith { field ->
            if (field == InputField.PASSWORD) {
                layoutInflater.inflate(R.layout.form_wifi_security, stack, true)
            }
            val block = layoutInflater.inflate(R.layout.item_input_field, stack, false)
            val layout = block.findViewById<TextInputLayout>(R.id.input_field_layout)
            val input = block.findViewById<TextInputEditText>(R.id.input_field_edit)
            stack.addView(block)
            val label = getString(field.label)
            layout.hint = getString(
                if (field.required) R.string.form_label_required else R.string.form_label_optional,
                label,
            )
            layout.placeholderText = getString(field.hint)
            input.isSingleLine = !field.multiline
            if (field == InputField.PASSWORD) {
                input.inputType = field.keyboard
                layout.endIconMode = TextInputLayout.END_ICON_PASSWORD_TOGGLE
            } else {
                // Request the right keyboard while allowing raw pasted text to be validated.
                input.setRawInputType(field.keyboard)
            }
            input.id = View.generateViewId()
            input.setText(draft.value(field))
            if (!field.multiline) {
                input.imeOptions = EditorInfo.IME_ACTION_DONE
                input.setOnEditorActionListener { _, actionId, _ ->
                    if (actionId != EditorInfo.IME_ACTION_DONE) {
                        false
                    } else {
                        view.requestFocus()
                        WindowCompat.getInsetsController(requireActivity().window, input)
                            .hide(WindowInsetsCompat.Type.ime())
                        true
                    }
                }
            }
            FormFieldView(block, layout, input)
        }

        fun updateValidation(): Boolean {
            val wifi = type == QrType.WIFI
            val secured = draft.security == WifiSecurity.WPA_PERSONAL
            fields[InputField.PASSWORD]?.block?.isVisible = secured
            var valid = !wifi || draft.security != null
            for ((field, binding) in fields) {
                if (field == InputField.PASSWORD && !secured) {
                    binding.layout.error = null
                    continue
                }
                val error = InputFormValidator.errorFor(field, draft.value(field))
                if (error != null) valid = false
                binding.layout.error = if (draft.showsError(field)) error?.let(::getString) else null
            }
            if (type == QrType.WEBSITE) {
                val showSuccess = draft.showsError(InputField.URL) && valid
                websiteStatus.isVisible = showSuccess || draft.value(InputField.URL).isEmpty()
                websiteStatus.setText(if (showSuccess) R.string.form_url_valid else R.string.form_hint_url_status)
                websiteStatus.setTextColor(websiteStatus.context.getColor(
                    if (showSuccess) R.color.form_validation_success else R.color.brand_secondary_text
                ))
                websiteStatus.setCompoundDrawablesRelativeWithIntrinsicBounds(
                    if (showSuccess) R.drawable.ic_input_valid else 0, 0, 0, 0,
                )
                fields.getValue(InputField.URL).layout.isEndIconVisible = draft.value(InputField.URL).isNotEmpty()
            }
            generate.isEnabled = valid && !generating
            return valid
        }

        for ((field, binding) in fields) {
            var focused = false
            binding.input.setOnFocusChangeListener { _, hasFocus ->
                if (!hasFocus && focused) {
                    draft.revealError(field)
                    updateValidation()
                }
                focused = hasFocus
            }
            binding.input.doAfterTextChanged {
                draft.update(field, it?.toString().orEmpty())
                updateValidation()
            }
        }

        if (type == QrType.WEBSITE) bindWebsiteControls(view, fields.getValue(InputField.URL))
        if (type == QrType.WIFI) bindWifiControls(view, draft, ::updateValidation)

        generate.setOnClickListener {
            fields.keys.forEach(draft::revealError)
            if (generating || !updateValidation()) return@setOnClickListener
            val payload = draft.payload(type)
            generating = true
            generate.isEnabled = false
            val app = requireContext().applicationContext
            viewLifecycleOwner.lifecycleScope.launch {
                val qr = draft.generate(type, payload) { HistoryRepository.open(app) }
                generating = false
                if (navController.currentDestination?.id != formDestination ||
                    !updateValidation() || payload != draft.payload(type)
                ) return@launch
                if (qr == null) {
                    Snackbar.make(view, R.string.preview_generation_failed, Snackbar.LENGTH_LONG)
                        .setAnchorView(requireActivity().findViewById(R.id.bottom_navigation_container))
                        .show()
                } else {
                    draft.preview = qr
                    WindowCompat.getInsetsController(requireActivity().window, view)
                        .hide(WindowInsetsCompat.Type.ime())
                    navController.navigate(if (historyEdit) R.id.action_history_edit_to_preview else R.id.action_input_form_to_preview)
                }
            }
        }
        updateValidation()
    }

    private fun bindWebsiteControls(view: View, field: FormFieldView) {
        val input = field.input
        field.layout.setStartIconDrawable(R.drawable.ic_input_link)
        field.layout.errorIconDrawable = null
        field.layout.endIconMode = TextInputLayout.END_ICON_CUSTOM
        field.layout.setEndIconDrawable(R.drawable.ic_input_clear)
        field.layout.setEndIconContentDescription(R.string.form_clear_website)
        field.layout.isEndIconCheckable = false
        field.layout.setEndIconOnClickListener { input.text?.clear() }

        field.block.findViewById<View>(R.id.input_field_paste).apply {
            isVisible = true
            setOnClickListener {
                val clipboard = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                val clip = clipboard.primaryClip
                val text = clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                if (text == null) {
                    Snackbar.make(view, R.string.form_clipboard_empty, Snackbar.LENGTH_SHORT).show()
                } else {
                    val editable = input.editableText
                    val start = input.selectionStart.takeIf { it >= 0 } ?: editable.length
                    val end = input.selectionEnd.takeIf { it >= 0 } ?: editable.length
                    val insertion = minOf(start, end)
                    editable.replace(insertion, maxOf(start, end), text)
                    input.setSelection(insertion + text.length)
                }
            }
        }
        view.findViewById<View>(R.id.input_form_website_controls).isVisible = true
        for ((id, literal) in listOf(
            R.id.input_form_insert_https to "https://",
            R.id.input_form_insert_www to "www.",
            R.id.input_form_insert_com to ".com",
        )) {
            view.findViewById<View>(id).setOnClickListener {
                val editable = input.editableText
                val cursor = input.selectionEnd.takeIf { it >= 0 } ?: editable.length
                editable.insert(cursor, literal)
                input.setSelection(cursor + literal.length)
            }
        }
    }

    private fun bindWifiControls(view: View, draft: InputFormViewModel, validate: () -> Boolean) {
        val security = view.findViewById<RadioGroup>(R.id.input_form_wifi_security)
        when (draft.security) {
            WifiSecurity.OPEN -> security.check(R.id.input_form_wifi_open)
            WifiSecurity.WPA_PERSONAL -> security.check(R.id.input_form_wifi_wpa)
            null -> security.clearCheck()
        }
        security.setOnCheckedChangeListener { _, selected ->
            draft.security = when (selected) {
                R.id.input_form_wifi_open -> WifiSecurity.OPEN
                R.id.input_form_wifi_wpa -> WifiSecurity.WPA_PERSONAL
                else -> null
            }
            validate()
        }
        view.findViewById<MaterialCheckBox>(R.id.input_form_wifi_hidden).apply {
            isChecked = draft.hiddenNetwork
            setOnCheckedChangeListener { _, checked -> draft.hiddenNetwork = checked }
        }
    }

    private data class FormFieldView(
        val block: View,
        val layout: TextInputLayout,
        val input: TextInputEditText,
    )
}
