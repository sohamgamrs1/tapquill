// SPDX-License-Identifier: GPL-3.0-only
package helium314.keyboard.latin.ai

import android.app.AlertDialog
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.edit
import helium314.keyboard.latin.LatinIME
import helium314.keyboard.latin.RichInputConnection
import helium314.keyboard.latin.utils.getPlatformDialogThemeContext
import helium314.keyboard.latin.utils.prefs
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/** Preference key for the Tapquill AI server address (for example https://your-server.vercel.app/api/refine). */
const val PREF_AI_SERVER = "tapquill_ai_server"

private const val MAX_CHARS = 6000
private val aiExecutor = Executors.newSingleThreadExecutor()
private val aiMain = Handler(Looper.getMainLooper())

/**
 * Tapquill AI refiner: takes the selected text (or the whole field when nothing is selected),
 * sends it to the Tapquill AI server and offers Replace / Try again / Cancel.
 */
fun onAiRefine(ime: LatinIME, connection: RichInputConnection) {
    val server = ime.prefs().getString(PREF_AI_SERVER, "").orEmpty().trim()
    if (server.isEmpty()) {
        showServerDialog(ime) { onAiRefine(ime, connection) }
        return
    }

    val selected = if (connection.hasSelection()) connection.getSelectedText(0)?.toString() else null
    val text: String
    val before: Int
    val after: Int
    val hadSelection: Boolean
    if (!selected.isNullOrEmpty()) {
        if (selected.length > MAX_CHARS) {
            showMessage(ime, "This selection is too long for Tapquill AI.")
            return
        }
        text = selected
        before = 0
        after = 0
        hadSelection = true
    } else {
        val b = connection.getTextBeforeCursor(MAX_CHARS, 0)?.toString().orEmpty()
        val a = connection.getTextAfterCursor(MAX_CHARS, 0)?.toString().orEmpty()
        if (b.isEmpty() && a.isEmpty()) {
            showMessage(ime, "Type some text first, then tap AI.")
            return
        }
        if (b.length >= MAX_CHARS || a.length >= MAX_CHARS) {
            showMessage(ime, "This text is too long for Tapquill AI. Select a shorter passage.")
            return
        }
        text = b + a
        before = b.length
        after = a.length
        hadSelection = false
    }

    showRefineDialog(ime, server, text, before, after, hadSelection)
}

private fun attachToImeWindow(dialog: AlertDialog, ime: LatinIME) {
    val window = dialog.window ?: return
    val params = window.attributes
    params.token = ime.window?.window?.decorView?.windowToken
    params.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG
    window.attributes = params
    window.addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM)
}

private fun showMessage(ime: LatinIME, message: String) {
    val dialog = AlertDialog.Builder(getPlatformDialogThemeContext(ime))
        .setTitle("Tapquill AI")
        .setMessage(message)
        .setPositiveButton(android.R.string.ok, null)
        .create()
    dialog.show()
    attachToImeWindow(dialog, ime)
}

private fun showServerDialog(ime: LatinIME, onSaved: () -> Unit) {
    val context = getPlatformDialogThemeContext(ime)
    val input = EditText(context).apply {
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        hint = "https://your-server.vercel.app/api/refine"
        setText(ime.prefs().getString(PREF_AI_SERVER, "").orEmpty())
    }
    val container = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(48, 24, 48, 0)
        addView(input)
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle("Tapquill AI server")
        .setMessage("Paste the address of your Tapquill AI server. It needs https://.")
        .setView(container)
        .setPositiveButton("Save") { _, _ ->
            ime.prefs().edit { putString(PREF_AI_SERVER, input.text.toString().trim()) }
            onSaved()
        }
        .setNegativeButton(android.R.string.cancel, null)
        .create()
    dialog.show()
    attachToImeWindow(dialog, ime)
}

private fun showRefineDialog(
    ime: LatinIME,
    server: String,
    text: String,
    before: Int,
    after: Int,
    hadSelection: Boolean,
) {
    val context = getPlatformDialogThemeContext(ime)
    val resultView = TextView(context).apply {
        this.text = "Refining…"
        setPadding(48, 32, 48, 32)
        textSize = 16f
    }
    val dialog = AlertDialog.Builder(context)
        .setTitle("Tapquill AI")
        .setView(resultView)
        .setPositiveButton("Replace", null)
        .setNegativeButton("Try again", null)
        .setNeutralButton(android.R.string.cancel) { d, _ -> d.dismiss() }
        .create()

    var latest = ""
    dialog.setOnShowListener {
        val replace = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
        val retry = dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
        replace.isEnabled = false
        retry.isEnabled = false

        replace.setOnClickListener {
            val ic = ime.currentInputConnection
            if (ic != null && latest.isNotEmpty()) {
                if (hadSelection) {
                    ic.commitText(latest, 1)
                } else {
                    ic.beginBatchEdit()
                    ic.deleteSurroundingText(before, after)
                    ic.commitText(latest, 1)
                    ic.endBatchEdit()
                }
            }
            dialog.dismiss()
        }
        retry.setOnClickListener {
            dialog.dismiss()
            onAiRefine(ime, ime.aiConnection)
        }

        aiExecutor.execute {
            val outcome = requestRefine(server, text)
            aiMain.post {
                if (!dialog.isShowing) return@post
                outcome.fold(
                    onSuccess = {
                        latest = it
                        resultView.text = it
                        replace.isEnabled = true
                        retry.isEnabled = true
                    },
                    onFailure = {
                        resultView.text = it.message ?: "Something went wrong while refining."
                        retry.isEnabled = true
                    },
                )
            }
        }
    }

    dialog.show()
    attachToImeWindow(dialog, ime)
}

private fun requestRefine(server: String, text: String): Result<String> {
    return try {
        val body = JSONObject().apply {
            put("text", text)
            put("mode", "professional")
        }.toString()
        val connection = (URL(server).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 60000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
        }
        connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = connection.responseCode
        val response = (if (code in 200..299) connection.inputStream else connection.errorStream)
            ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        connection.disconnect()
        if (code in 200..299) {
            val result = JSONObject(response).optString("result").trim()
            if (result.isEmpty()) Result.failure(Exception("The server sent an empty answer. Try again."))
            else Result.success(result)
        } else {
            val message = runCatching { JSONObject(response).optString("error") }.getOrNull().orEmpty()
            Result.failure(
                Exception(
                    when {
                        code == 429 -> "Too many requests right now. Wait a minute and try again."
                        message.isNotBlank() -> message
                        else -> "The AI server had a problem (error $code). Try again."
                    }
                )
            )
        }
    } catch (error: Exception) {
        Result.failure(Exception("Could not reach the AI server. Check your connection and the server address."))
    }
}
