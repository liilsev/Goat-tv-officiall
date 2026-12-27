package com.example.browser

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.graphics.Color
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.CheckedTextView
import android.widget.EditText
import android.widget.LinearLayout
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import java.util.Calendar
import java.util.Locale

/**
 * The dialogs a web page can ask for. Without them GeckoView silently cancels
 * dropdowns, alerts, logins and pickers.
 */
internal object PagePrompts {

    fun alert(activity: Activity?, prompt: PromptDelegate.AlertPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, _ ->
            builder.setTitle(prompt.title).setMessage(prompt.message).setPositiveButton(android.R.string.ok, null)
        }

    fun confirm(activity: Activity?, prompt: PromptDelegate.ButtonPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            builder.setTitle(prompt.title).setMessage(prompt.message)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    answer(prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE))
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    answer(prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE))
                }
        }

    fun text(activity: Activity?, prompt: PromptDelegate.TextPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            val input = EditText(builder.context).apply { setText(prompt.defaultValue.orEmpty()) }
            builder.setTitle(prompt.title).setMessage(prompt.message).setView(padded(input))
                .setPositiveButton(android.R.string.ok) { _, _ -> answer(prompt.confirm(input.text.toString())) }
                .setNegativeButton(android.R.string.cancel, null)
        }

    fun auth(activity: Activity?, prompt: PromptDelegate.AuthPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            val passwordOnly = prompt.authOptions.flags and PromptDelegate.AuthPrompt.AuthOptions.Flags.ONLY_PASSWORD != 0
            val user = EditText(builder.context).apply {
                hint = "Username"
                setText(prompt.authOptions.username.orEmpty())
                visibility = if (passwordOnly) View.GONE else View.VISIBLE
            }
            val password = EditText(builder.context).apply {
                hint = "Password"
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            builder.setTitle(prompt.title ?: "Sign in").setMessage(prompt.message).setView(padded(user, password))
                .setPositiveButton("Sign in") { _, _ ->
                    answer(
                        if (passwordOnly) prompt.confirm(password.text.toString())
                        else prompt.confirm(user.text.toString(), password.text.toString()),
                    )
                }
                .setNegativeButton(android.R.string.cancel, null)
        }

    /** A `<select>` element, or a menu built by the page. */
    fun choice(activity: Activity?, prompt: PromptDelegate.ChoicePrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            val rows = mutableListOf<Pair<PromptDelegate.ChoicePrompt.Choice, Boolean>>()
            fun add(choices: Array<PromptDelegate.ChoicePrompt.Choice>) {
                choices.forEach { choice ->
                    val children = choice.items
                    if (children != null) {
                        rows += choice to true
                        add(children)
                    } else if (!choice.separator) {
                        rows += choice to false
                    }
                }
            }
            add(prompt.choices)

            val multiple = prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
            val checked = rows.map { it.first.selected }.toBooleanArray()
            val adapter = object : ArrayAdapter<Pair<PromptDelegate.ChoicePrompt.Choice, Boolean>>(
                builder.context,
                if (multiple) android.R.layout.simple_list_item_multiple_choice else android.R.layout.simple_list_item_single_choice,
                rows,
            ) {
                override fun areAllItemsEnabled() = false
                override fun isEnabled(position: Int) = !rows[position].second && !rows[position].first.disabled
                override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                    val view = super.getView(position, convertView, parent) as CheckedTextView
                    val (choice, heading) = rows[position]
                    view.text = choice.label
                    view.alpha = if (heading || choice.disabled) 0.5f else 1f
                    view.isChecked = !heading && checked[position]
                    return view
                }
            }
            builder.setTitle(prompt.title)
            if (multiple) {
                builder.setAdapter(adapter, null)
                    .setPositiveButton(android.R.string.ok) { _, _ ->
                        val ids = rows.indices.filter { checked[it] && !rows[it].second }.map { rows[it].first.id }
                        answer(prompt.confirm(ids.toTypedArray()))
                    }
                    .setNegativeButton(android.R.string.cancel, null)
            } else {
                builder.setAdapter(adapter) { _, which -> answer(prompt.confirm(rows[which].first.id)) }
            }
            if (multiple) {
                // Ticking a row must not close the dialog.
                return@show builder.create().also { dialog ->
                    dialog.setOnShowListener {
                        dialog.listView.setOnItemClickListener { _, view, position, _ ->
                            checked[position] = !checked[position]
                            (view as CheckedTextView).isChecked = checked[position]
                        }
                    }
                }
            }
            null
        }

    fun color(activity: Activity?, prompt: PromptDelegate.ColorPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            val colors = listOf(
                "#000000", "#ffffff", "#f44336", "#e91e63", "#9c27b0", "#673ab7", "#3f51b5", "#2196f3",
                "#00bcd4", "#009688", "#4caf50", "#8bc34a", "#ffeb3b", "#ff9800", "#795548", "#607d8b",
            )
            val input = EditText(builder.context).apply { setText(prompt.defaultValue ?: "#000000") }
            val swatches = LinearLayout(builder.context).apply { orientation = LinearLayout.VERTICAL }
            colors.chunked(4).forEach { line ->
                swatches.addView(
                    LinearLayout(builder.context).apply {
                        line.forEach { hex ->
                            addView(
                                View(builder.context).apply {
                                    setBackgroundColor(Color.parseColor(hex))
                                    contentDescription = hex
                                    setOnClickListener { input.setText(hex) }
                                },
                                LinearLayout.LayoutParams(0, dp(builder, 44), 1f).apply { setMargins(6, 6, 6, 6) },
                            )
                        }
                    },
                )
            }
            builder.setTitle(prompt.title ?: "Pick a color").setView(padded(swatches, input))
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    val value = input.text.toString().trim()
                    if (value.matches(Regex("#[0-9a-fA-F]{6}"))) answer(prompt.confirm(value.lowercase()))
                }
                .setNegativeButton(android.R.string.cancel, null)
        }

    fun dateTime(activity: Activity?, prompt: PromptDelegate.DateTimePrompt): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        if (activity == null || activity.isFinishing) {
            result.complete(prompt.dismiss())
            return result
        }
        var done = false
        fun finish(value: String?) {
            if (done) return
            done = true
            result.complete(if (value == null) prompt.dismiss() else prompt.confirm(value))
        }
        val now = Calendar.getInstance()
        val start = prompt.defaultValue.orEmpty()
        Regex("^(\\d{4})-(\\d{2})(?:-(\\d{2}))?").find(start)?.destructured?.let { (year, month, day) ->
            now.set(year.toInt(), month.toInt() - 1, day.toIntOrNull() ?: 1)
        }

        fun pickTime(prefix: String) {
            TimePickerDialog(
                activity,
                { _, hour, minute -> finish(prefix + "%02d:%02d".format(Locale.US, hour, minute)) },
                now.get(Calendar.HOUR_OF_DAY),
                now.get(Calendar.MINUTE),
                true,
            ).apply { setOnDismissListener { finish(null) } }.show()
        }

        val type = prompt.type
        if (type == PromptDelegate.DateTimePrompt.Type.TIME) {
            pickTime("")
            return result
        }
        var picked = false
        DatePickerDialog(
            activity,
            { _, year, month, day ->
                picked = true
                val date = "%04d-%02d-%02d".format(Locale.US, year, month + 1, day)
                when (type) {
                    PromptDelegate.DateTimePrompt.Type.MONTH -> finish(date.take(7))
                    PromptDelegate.DateTimePrompt.Type.WEEK -> {
                        val week = Calendar.getInstance().apply {
                            firstDayOfWeek = Calendar.MONDAY
                            minimalDaysInFirstWeek = 4
                            set(year, month, day)
                        }
                        finish("%04d-W%02d".format(Locale.US, week.weekYear, week.get(Calendar.WEEK_OF_YEAR)))
                    }
                    PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> pickTime("${date}T")
                    else -> finish(date)
                }
            },
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH),
        ).apply { setOnDismissListener { if (!picked) finish(null) } }.show()
        return result
    }

    fun leavePage(activity: Activity?, prompt: PromptDelegate.BeforeUnloadPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            builder.setTitle("Leave this page?").setMessage("Changes you made may not be saved.")
                .setPositiveButton("Leave") { _, _ -> answer(prompt.confirm(AllowOrDeny.ALLOW)) }
                .setNegativeButton("Stay") { _, _ -> answer(prompt.confirm(AllowOrDeny.DENY)) }
        }

    fun resubmit(activity: Activity?, prompt: PromptDelegate.RepostConfirmPrompt): GeckoResult<PromptResponse> =
        show(activity, prompt) { builder, answer ->
            builder.setTitle("Send the form again?").setMessage("This may repeat an action such as a payment.")
                .setPositiveButton("Send") { _, _ -> answer(prompt.confirm(AllowOrDeny.ALLOW)) }
                .setNegativeButton(android.R.string.cancel) { _, _ -> answer(prompt.confirm(AllowOrDeny.DENY)) }
        }

    fun saveLogin(
        activity: Activity?,
        request: PromptDelegate.AutocompleteRequest<Autocomplete.LoginSaveOption>,
    ): GeckoResult<PromptResponse> =
        show(activity, request) { builder, answer ->
            val option = request.options.first()
            builder.setTitle("Save password?")
                .setMessage("${option.value.username}\n${option.value.origin}")
                .setPositiveButton("Save") { _, _ -> answer(request.confirm(option)) }
                .setNegativeButton("Not now", null)
        }

    fun pickLogin(
        activity: Activity?,
        request: PromptDelegate.AutocompleteRequest<Autocomplete.LoginSelectOption>,
    ): GeckoResult<PromptResponse> =
        show(activity, request) { builder, answer ->
            val names = request.options.map { it.value.username.ifBlank { "(no username)" } }.toTypedArray()
            builder.setTitle("Sign in as").setItems(names) { _, which -> answer(request.confirm(request.options[which])) }
        }

    /**
     * Builds and shows one dialog. Closing it without answering cancels the prompt.
     * [build] may return its own dialog, or null to use the builder's.
     */
    private fun show(
        activity: Activity?,
        prompt: PromptDelegate.BasePrompt,
        build: (AlertDialog.Builder, (PromptResponse) -> Unit) -> Any?,
    ): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        if (activity == null || activity.isFinishing) {
            result.complete(prompt.dismiss())
            return result
        }
        var done = false
        fun answer(response: PromptResponse) {
            if (done) return
            done = true
            result.complete(response)
        }
        val builder = AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
        val dialog = build(builder, ::answer) as? AlertDialog ?: builder.create()
        dialog.setOnDismissListener { if (!done) answer(prompt.dismiss()) }
        dialog.show()
        return result
    }

    private fun dp(builder: AlertDialog.Builder, value: Int): Int =
        (value * builder.context.resources.displayMetrics.density).toInt()

    private fun padded(vararg views: View): View {
        val context = views.first().context
        val side = (20 * context.resources.displayMetrics.density).toInt()
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(side, 0, side, 0)
            views.forEach { addView(it) }
        }
    }
}
