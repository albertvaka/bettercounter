package org.kde.bettercounter.ui.editdialog

import android.content.Context
import android.content.DialogInterface
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.AdapterView
import android.widget.LinearLayout
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.widget.addTextChangedListener
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputLayout
import org.kde.bettercounter.R
import org.kde.bettercounter.databinding.CounterSettingsBinding
import org.kde.bettercounter.persistence.CounterMetadata
import org.kde.bettercounter.persistence.CounterSummary
import org.kde.bettercounter.persistence.Interval
import org.kde.bettercounter.ui.main.MainActivityViewModel

class CounterSettingsDialogBuilder(private val context: Context, private val viewModel: MainActivityViewModel) {

    private val builder = MaterialAlertDialogBuilder(context)
    private val binding: CounterSettingsBinding = CounterSettingsBinding.inflate(LayoutInflater.from(context))
    private val intervalAdapter = IntervalAdapter(context)
    private val colorAdapter = ColorAdapter(context)
    private var onSaveListener: (counterMetadata: CounterMetadata) -> Unit = { _ -> }
    private var previousName: String? = null
    private var goal = 0

    init {
        builder.setView(binding.root)

        binding.spinnerInterval.adapter = intervalAdapter

        // The material equivalent to a spinner is an AutoCompleteTextEdit with the ExposedDropdown
        // style and some settings tweaked to always show all the "autocomplete" options once clicked.
        // However, despite both the Spinner and the AutoCompleteTextEdit using a ListPopupWindow to
        // display the dropdown with the list of options, the Spinner sets the layout type to
        // TYPE_APPLICATION_SUB_PANEL and the AutoCompleteTextEdit doesn't. We want this setting
        // because it makes the dropdown be displayed above the on-screen keyboard. This prevents the
        // dialog moving up and down and lets the user enter the name for the counter before or after
        // the other options. So we are displaying the selected option in a TextView for the material
        // looks but using a hidden Spinner for the dropdown behavior.
        binding.fakeSpinnerIntervalBox.setOnClickListener {
            binding.spinnerInterval.performClick()
        }
        binding.fakeSpinnerInterval.setOnClickListener {
            binding.spinnerInterval.performClick()
        }
        binding.fakeSpinnerIntervalBox.endIconMode = TextInputLayout.END_ICON_CUSTOM
        binding.fakeSpinnerIntervalBox.endIconDrawable = AppCompatResources.getDrawable(context, com.google.android.material.R.drawable.mtrl_dropdown_arrow)
        binding.fakeSpinnerInterval.isLongClickable = false
        // Expose the fake spinner to accessibility services as a single dropdown node with
        // its label and the selected value, instead of an unlabeled box, text field and icon.
        binding.fakeSpinnerIntervalBox.contentDescription = context.getString(R.string.display_interval)
        binding.fakeSpinnerIntervalBox.findViewById<View>(com.google.android.material.R.id.text_input_end_icon)
            ?.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        ViewCompat.setAccessibilityDelegate(binding.fakeSpinnerIntervalBox, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Spinner::class.java.name
            }
        })
        binding.fakeSpinnerInterval.addTextChangedListener {
            ViewCompat.setStateDescription(binding.fakeSpinnerIntervalBox, it?.toString())
        }
        binding.spinnerInterval.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>, view: View, position: Int, id: Long) {
                binding.fakeSpinnerInterval.setText(intervalAdapter.getItem(position))
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {
                // no-op
            }
        }

        binding.colorpicker.adapter = colorAdapter
        binding.colorpicker.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)

        binding.goalInputBox.setStartIconOnClickListener {
            if (goal > 0) {
                goal -= 1
                updateGoalText()
            }
        }
        binding.goalInputBox.setEndIconOnClickListener {
            goal += 1
            updateGoalText()
        }

        binding.goalInput.addTextChangedListener {
            goal = it.toString().toIntOrNull() ?: 0
            if (goal == 0) {
                it?.clear()
            }
            binding.goalInput.isCursorVisible = binding.goalInput.hasFocus() && (goal != 0)
        }

        binding.goalInput.setOnFocusChangeListener { _, hasFocus ->
            binding.goalInput.isCursorVisible = hasFocus && (goal != 0)
        }

        builder.setPositiveButton(R.string.save, null)
        builder.setNegativeButton(R.string.cancel, null)

        binding.intervalGoalRow.viewTreeObserver.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                val row = binding.intervalGoalRow
                if (row.width <= 0) return true
                row.viewTreeObserver.takeIf { it.isAlive }?.removeOnPreDrawListener(this)

                val intervalActual = binding.intervalWrapper.width
                val goalActual = binding.goalInputBox.width

                val unspec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                binding.intervalWrapper.measure(unspec, unspec)
                binding.goalInputBox.measure(unspec, unspec)
                val intervalWrap = binding.intervalWrapper.measuredWidth
                val goalWrap = binding.goalInputBox.measuredWidth

                val squeezed = intervalActual < intervalWrap || goalActual < goalWrap
                if (!squeezed) return true

                row.orientation = LinearLayout.VERTICAL
                val goalLp = binding.goalInputBox.layoutParams as ViewGroup.MarginLayoutParams
                goalLp.topMargin = goalLp.marginStart
                goalLp.marginStart = 0
                binding.goalInputBox.layoutParams = goalLp
                return false
            }
        })
    }

    private fun updateGoalText() {
        if (goal > 0) {
            binding.goalInput.setText(goal.toString())
        } else {
            binding.goalInput.text?.clear() // will show the hint, which is "Ø"
        }
    }

    fun forNewCounter(): CounterSettingsDialogBuilder {
        builder.setTitle(R.string.add_counter)
        binding.fakeSpinnerInterval.setText(Interval.DEFAULT.toHumanReadableResourceId())
        binding.spinnerInterval.setSelection(intervalAdapter.positionOf(Interval.DEFAULT))
        updateGoalText()
        return this
    }

    fun forExistingCounter(counter: CounterSummary): CounterSettingsDialogBuilder {
        builder.setTitle(R.string.edit_counter)
        previousName = counter.name
        binding.nameEditBox.isHintAnimationEnabled = false
        binding.nameEdit.setText(counter.name)
        binding.nameEditBox.isHintAnimationEnabled = true
        binding.fakeSpinnerInterval.setText(counter.interval.toHumanReadableResourceId())
        binding.spinnerInterval.setSelection(intervalAdapter.positionOf(counter.interval))
        colorAdapter.selectedColor = counter.color
        goal = counter.goal
        updateGoalText()
        return this
    }

    fun setOnSaveListener(onSave: (counterMetadata: CounterMetadata) -> Unit): CounterSettingsDialogBuilder {
        onSaveListener = onSave
        return this
    }

    fun setOnDeleteListener(onClickListener: DialogInterface.OnClickListener): CounterSettingsDialogBuilder {
        builder.setNeutralButton(R.string.delete_or_reset, onClickListener)
        return this
    }

    fun setOnDismissListener(onClickListener: DialogInterface.OnDismissListener): CounterSettingsDialogBuilder {
        builder.setOnDismissListener(onClickListener)
        return this
    }

    fun show(): AlertDialog {
        val dialog = builder.show()
        // Override the listener last (after showing) instead of passing it to setPositiveButton so we can decide when to dismiss the dialog
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
            val name = binding.nameEdit.text.toString().trim()
            when {
                name.isBlank() -> {
                    binding.nameEdit.error = context.getString(R.string.name_cant_be_blank)
                }
                name != previousName && viewModel.counterExists(name) -> {
                    binding.nameEdit.error = context.getString(R.string.already_exists)
                }
                else -> {
                    onSaveListener(
                        CounterMetadata(
                            name,
                            intervalAdapter.itemAt(binding.spinnerInterval.selectedItemPosition),
                            goal,
                            colorAdapter.selectedColor,
                        )
                    )
                    dialog.dismiss()
                }
            }
        }
        if (binding.nameEdit.text.isNullOrEmpty()) {
            binding.nameEdit.requestFocus()
            dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        }
        return dialog
    }
}