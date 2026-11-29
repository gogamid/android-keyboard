package org.futo.inputmethod.latin.uix.actions

import android.text.InputType
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.Action
import org.futo.inputmethod.latin.uix.ActionWindow
import org.futo.inputmethod.latin.uix.CloseResult
import org.futo.inputmethod.latin.uix.KeyboardManagerForAction
import org.futo.inputmethod.latin.uix.actions.writing.ChatCompletionsProvider
import org.futo.inputmethod.latin.uix.actions.writing.MAX_WRITING_TEXT
import org.futo.inputmethod.latin.uix.actions.writing.WritingConfig
import org.futo.inputmethod.latin.uix.actions.writing.WritingConfigStore
import org.futo.inputmethod.latin.uix.actions.writing.WritingHttpError
import org.futo.inputmethod.latin.uix.actions.writing.WritingSettings
import org.futo.inputmethod.latin.uix.actions.writing.WritingSettingsRoute
import org.futo.inputmethod.latin.uix.settings.SettingsActivity

val GrammarAction = Action(
    icon = R.drawable.icon_spellcheck,
    name = R.string.writing_grammar,
    simplePressImpl = null,
    windowImpl = { manager, _ -> GrammarWindow(manager) },
    settingsMenu = WritingSettings,
)

internal fun writingAllowed(inputType: Int, imeOptions: Int): Boolean {
    if (inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_TEXT ||
        imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0) return false
    return when (inputType and InputType.TYPE_MASK_VARIATION) {
        InputType.TYPE_TEXT_VARIATION_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
        InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD -> false
        else -> true
    }
}

private class GrammarWindow(private val manager: KeyboardManagerForAction) : ActionWindow() {
    private val ime = manager.getLatinIMEForDebug()
    private val context = manager.getContext()
    private val revision = ime.writingEditorRevision
    private val connection = eligibleConnection()
    private val selected = connection?.selectedText()
    private var config by mutableStateOf<WritingConfig?>(null)
    private var loaded by mutableStateOf(false)
    private var error by mutableStateOf<Int?>(null)
    private var result by mutableStateOf<String?>(null)
    private var loading by mutableStateOf(false)
    private var request: Job? = null

    private fun InputConnection.selectedText(): String? =
        runCatching { getSelectedText(0)?.toString() }.getOrNull()

    private fun eligibleConnection(): InputConnection? {
        val editor = ime.currentInputEditorInfo ?: return null
        if (manager.isDeviceLocked() || ime.isInputConnectionOverridden ||
            editor.packageName == context.packageName ||
            !writingAllowed(editor.inputType, editor.imeOptions)) return null
        return ime.currentInputConnection
    }

    private fun stillSelected(): Boolean =
        ime.writingEditorRevision == revision && connection != null &&
            eligibleConnection() === connection && connection.selectedText() == selected

    @Composable
    override fun windowName() = stringResource(R.string.writing_grammar)

    @Composable
    override fun WindowContents(keyboardShown: Boolean) {
        LaunchedEffect(Unit) {
            config = withContext(Dispatchers.IO) {
                runCatching { WritingConfigStore.read(context) }.getOrNull()
            }
            loaded = true
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            when {
                connection == null -> Text(stringResource(R.string.writing_private))
                selected.isNullOrBlank() -> Text(stringResource(R.string.writing_select))
                selected.length > MAX_WRITING_TEXT -> Text(stringResource(R.string.writing_too_long))
                !loaded -> Text(stringResource(R.string.writing_loading))
                else -> {
                    val current = config
                    val destination = current?.validatedEndpoint()
                    val edited = result
                    when {
                        current == null || destination == null -> {
                            Button(onClick = {
                                manager.closeActionWindow()
                                SettingsActivity.openToNavDest(context, WritingSettingsRoute)
                            }) { Text(stringResource(R.string.writing_setup)) }
                        }
                        loading -> Text(stringResource(R.string.writing_working))
                        edited != null -> {
                            Text(edited)
                            Button(onClick = { replace(edited) }) {
                                Text(stringResource(R.string.writing_replace))
                            }
                        }
                        else -> {
                            val host = if (destination.host.contains(':')) "[${destination.host}]" else destination.host
                            Text(stringResource(R.string.writing_send_notice, "${destination.scheme}://$host:${destination.port}"))
                            if (!destination.isHttps) Text(stringResource(R.string.writing_cleartext))
                            Button(onClick = { send(current, selected) }) {
                                Text(stringResource(R.string.writing_send))
                            }
                        }
                    }
                    error?.let { Text(stringResource(it)) }
                }
            }
        }
    }

    private fun send(config: WritingConfig, input: String) {
        if (loading || !stillSelected()) {
            error = R.string.writing_selection_changed
            return
        }
        error = null
        loading = true
        request = manager.getLifecycleScope().launch {
            try {
                val rewritten = ChatCompletionsProvider.rewrite(config, input)
                if (stillSelected()) result = rewritten else error = R.string.writing_selection_changed
            } catch (e: CancellationException) {
                throw e
            } catch (e: WritingHttpError) {
                error = when (e.status) {
                    401, 403 -> R.string.writing_auth_error
                    429 -> R.string.writing_rate_error
                    else -> R.string.writing_request_error
                }
            } catch (_: Exception) {
                error = R.string.writing_request_error
            } finally {
                loading = false
            }
        }
    }

    private fun replace(text: String) {
        val editor = connection ?: return
        if (!stillSelected()) {
            result = null
            error = R.string.writing_selection_changed
            return
        }
        // A composing span can take precedence over the selection in some editors.
        val committed = runCatching {
            editor.finishComposingText() && stillSelected() && editor.commitText(text, 1)
        }.getOrDefault(false)
        if (committed) manager.closeActionWindow() else error = R.string.writing_replace_error
    }

    override fun close(): CloseResult {
        request?.cancel()
        config = null
        result = null
        return CloseResult.Default
    }
}
