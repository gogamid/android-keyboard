package org.futo.inputmethod.latin.uix.actions.writing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.uix.settings.UserSettingsMenu
import org.futo.inputmethod.latin.uix.settings.userSettingDecorationOnly

internal const val WritingSettingsRoute = "actions/writing_grammar"

internal val WritingSettings = UserSettingsMenu(
    title = R.string.writing_settings_title,
    navPath = WritingSettingsRoute,
    registerNavPath = true,
    settings = listOf(userSettingDecorationOnly { WritingSettingsForm() }),
)

@Composable
private fun WritingSettingsForm() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val defaults = remember { WritingConfig() }
    var endpoint by remember { mutableStateOf(defaults.endpoint) }
    var savedEndpoint by remember { mutableStateOf(defaults.endpoint) }
    var model by remember { mutableStateOf(defaults.model) }
    var prompt by remember { mutableStateOf(defaults.prompt) }
    var key by remember { mutableStateOf("") }
    var storedKey by remember { mutableStateOf("") }
    var keyCleared by remember { mutableStateOf(false) }
    var working by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(Unit) {
        val stored = withContext(Dispatchers.IO) {
            runCatching { WritingConfigStore.read(context) }
        }
        stored.getOrNull()?.let {
            endpoint = it.endpoint
            savedEndpoint = it.endpoint
            model = it.model
            prompt = it.prompt
            storedKey = it.key
        }
        if (stored.isFailure) status = R.string.writing_save_error
        working = false
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.writing_settings_info))
        OutlinedTextField(endpoint, { endpoint = it; status = null }, Modifier.fillMaxWidth(),
            enabled = !working, label = { Text(stringResource(R.string.writing_endpoint)) },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
        OutlinedTextField(model, { model = it; status = null }, Modifier.fillMaxWidth(),
            enabled = !working, label = { Text(stringResource(R.string.writing_model)) }, singleLine = true)
        OutlinedTextField(key, { key = it; status = null }, Modifier.fillMaxWidth(),
            enabled = !working, label = { Text(stringResource(R.string.writing_key)) },
            supportingText = {
                if (storedKey.isNotEmpty() && !keyCleared) Text(stringResource(R.string.writing_key_stored))
            },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        if (storedKey.isNotEmpty() && !keyCleared) {
            Button(enabled = !working, onClick = { keyCleared = true; key = ""; status = null }) {
                Text(stringResource(R.string.writing_clear_key))
            }
        }
        OutlinedTextField(prompt, { prompt = it; status = null }, Modifier.fillMaxWidth(),
            enabled = !working, label = { Text(stringResource(R.string.writing_prompt)) }, minLines = 3)
        Button(enabled = !working, onClick = {
            val url = endpoint.trim()
            // Require deliberate re-entry before forwarding a saved credential to a new URL.
            if (storedKey.isNotEmpty() && !keyCleared && key.isBlank() && url != savedEndpoint) {
                status = R.string.writing_key_endpoint_changed
                return@Button
            }
            val config = WritingConfig(url, model.trim(),
                key.trim().ifEmpty { if (keyCleared) "" else storedKey }, prompt.trim())
            if (config.validatedEndpoint() == null) {
                status = R.string.writing_bad_config
                return@Button
            }
            working = true
            scope.launch {
                val saved = withContext(Dispatchers.IO) {
                    runCatching { WritingConfigStore.save(context, config) }.isSuccess
                }
                if (saved) {
                    savedEndpoint = config.endpoint
                    storedKey = config.key
                    key = ""
                    keyCleared = false
                }
                status = if (saved) R.string.writing_saved else R.string.writing_save_error
                working = false
            }
        }) { Text(stringResource(R.string.writing_save)) }
        status?.let { Text(stringResource(it)) }
    }
}
