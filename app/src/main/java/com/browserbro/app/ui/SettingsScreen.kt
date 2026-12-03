package com.browserbro.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.BuildConfig
import com.browserbro.app.ai.AiProvider
import com.browserbro.app.ai.AiProviderStore
import com.browserbro.app.ai.AiProviderType
import com.browserbro.app.ai.ModelFetcher
import com.browserbro.app.ai.ThinkingLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val DangerRed = Color(0xFFF28B82)
private val AddCardBg = Color(0xFF292A2D)

/**
 * Full-screen settings page. Replaces the old single-key dialog: users can add
 * any number of AI providers and switch models from one place.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SettingsScreen(
    onClose: () -> Unit,
    onClearHistory: () -> Unit,
) {
    var providers by remember { mutableStateOf(AiProviderStore.all()) }
    var activeId by remember { mutableStateOf(AiProviderStore.activeProviderId()) }
    var editorOpen by remember { mutableStateOf(false) }
    var editingProvider by remember { mutableStateOf<AiProvider?>(null) }
    var showClearHistory by remember { mutableStateOf(false) }

    val reload: () -> Unit = {
        providers = AiProviderStore.all()
        activeId = AiProviderStore.activeProviderId()
    }

    BackHandler {
        if (editorOpen) editorOpen = false else onClose()
    }

    Box(modifier = Modifier.fillMaxSize().background(ChromeToolbarBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            SettingsTopBar(title = "Settings", onBack = onClose) {
                TextButton(onClick = {
                    editingProvider = null
                    editorOpen = true
                }) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = null,
                        tint = ChromeAccent,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add", color = ChromeAccent, fontWeight = FontWeight.Medium)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = 36.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    ActiveAiCard(
                        provider = providers.firstOrNull { it.id == activeId }
                            ?: providers.firstOrNull()
                    )
                }

                item {
                    SectionTitle(
                        title = "AI providers",
                        subtitle = if (providers.isEmpty()) {
                            "Add one to power the assistant"
                        } else {
                            "${providers.size} configured · tap a model to use it"
                        }
                    )
                }

                if (providers.isEmpty()) {
                    item {
                        EmptyProvidersCard(onAdd = {
                            editingProvider = null
                            editorOpen = true
                        })
                    }
                } else {
                    items(providers, key = { it.id }) { provider ->
                        ProviderCard(
                            provider = provider,
                            active = provider.id == activeId,
                            onSelectProvider = {
                                AiProviderStore.setActiveProvider(provider.id)
                                reload()
                            },
                            onSelectModel = { model ->
                                AiProviderStore.setActiveModel(provider.id, model)
                                reload()
                            },
                            onEdit = {
                                editingProvider = provider
                                editorOpen = true
                            }
                        )
                    }
                }

                item { SectionTitle(title = "Privacy", subtitle = null) }

                item {
                    SettingsRow(
                        title = "Clear browsing history",
                        subtitle = "History only — bookmarks stay.",
                        onClick = { showClearHistory = true }
                    )
                }

                item {
                    Text(
                        text = "Browser Bro ${BuildConfig.VERSION_NAME}",
                        color = ChromeHintColor,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp)
                    )
                }
            }
        }

        if (editorOpen) {
            ProviderEditorScreen(
                initial = editingProvider,
                onDismiss = { editorOpen = false },
                onDone = {
                    editorOpen = false
                    reload()
                }
            )
        }
    }

    if (showClearHistory) {
        AlertDialog(
            onDismissRequest = { showClearHistory = false },
            title = { Text("Clear browsing history?") },
            text = { Text("This removes local history. Bookmarks are not affected.") },
            confirmButton = {
                TextButton(onClick = {
                    onClearHistory()
                    showClearHistory = false
                }) {
                    Text("Clear", color = ChromeAccent)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearHistory = false }) { Text("Cancel") }
            }
        )
    }
}

// ---------------------------------------------------------------------------
// Settings: overview
// ---------------------------------------------------------------------------
@Composable
private fun SettingsTopBar(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(start = 4.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = ChromeIconColor
                )
            }
            Text(
                text = title,
                color = ChromeTextColor,
                fontSize = 20.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f)
            )
            actions()
        }
        HorizontalDivider(color = ChromeDivider, thickness = 1.dp)
    }
}

@Composable
private fun ActiveAiCard(provider: AiProvider?) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF1E3A5F),
                        Color(0xFF243447),
                        Color(0xFF1F2E2A)
                    )
                )
            )
            .border(1.dp, ChromeDivider, RoundedCornerShape(20.dp))
            .padding(18.dp)
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = ChromeAccent,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "ACTIVE AI",
                    color = ChromeHintColor,
                    fontSize = 11.sp,
                    letterSpacing = 1.2.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            if (provider == null) {
                Text(
                    text = "No provider yet",
                    color = ChromeTextColor,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Add Gemini, OpenAI, OpenRouter or any OpenAI-compatible API below.",
                    color = ChromeHintColor,
                    fontSize = 13.sp
                )
            } else {
                Text(
                    text = provider.name,
                    color = ChromeTextColor,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF81C995))
                    )
                    Spacer(modifier = Modifier.width(7.dp))
                    Text(
                        text = provider.resolvedModel.ifBlank { "No model selected" },
                        color = ChromeAccent,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "${provider.type.label} · ${provider.models.size} model" +
                        if (provider.models.size == 1) "" else "s",
                    color = ChromeHintColor,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String?) {
    Column(modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)) {
        Text(
            text = title,
            color = ChromeTextColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        if (!subtitle.isNullOrBlank()) {
            Text(text = subtitle, color = ChromeHintColor, fontSize = 12.sp)
        }
    }
}

@Composable
private fun EmptyProvidersCard(onAdd: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AddCardBg)
            .border(1.dp, ChromeDivider, RoundedCornerShape(16.dp))
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(ChromeAccent.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = ChromeAccent,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = "Add your first provider",
            color = ChromeTextColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Use your own API keys. Keys stay on this device.",
            color = ChromeHintColor,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(14.dp))
        TextButton(onClick = onAdd) {
            Icon(
                Icons.Filled.Add,
                contentDescription = null,
                tint = ChromeAccent,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add provider", color = ChromeAccent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderCard(
    provider: AiProvider,
    active: Boolean,
    onSelectProvider: () -> Unit,
    onSelectModel: (String) -> Unit,
    onEdit: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AddCardBg)
            .border(
                1.dp,
                if (active) ChromeAccent.copy(alpha = 0.45f) else ChromeDivider,
                RoundedCornerShape(16.dp)
            )
            .clickable(onClick = onSelectProvider)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ProviderAvatar(provider)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = provider.name,
                    color = ChromeTextColor,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${provider.type.label} · ${hostOf(provider.baseUrl)}",
                    color = ChromeHintColor,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (active) {
                ActivePill()
                Spacer(modifier = Modifier.width(2.dp))
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                Icon(
                    Icons.Filled.Edit,
                    contentDescription = "Edit ${provider.name}",
                    tint = ChromeHintColor,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        if (provider.models.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                provider.models.forEach { model ->
                    ModelChip(
                        model = model,
                        selected = active && provider.resolvedModel == model,
                        onClick = { onSelectModel(model) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProviderAvatar(provider: AiProvider) {
    val accent = when (provider.type) {
        AiProviderType.GEMINI -> Color(0xFF8AB4F8)
        AiProviderType.OPENAI -> Color(0xFF81C995)
        AiProviderType.OPENROUTER -> Color(0xFFC58AF9)
        AiProviderType.GROQ -> Color(0xFFFDD663)
        AiProviderType.DEEPSEEK -> Color(0xFF78D9EC)
        AiProviderType.TOGETHER -> Color(0xFFFCAD70)
        AiProviderType.CUSTOM -> Color(0xFFBDC1C6)
    }
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = provider.name.take(1).uppercase().ifBlank { "?" },
            color = accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ActivePill() {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(ChromeAccent.copy(alpha = 0.16f))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = "Active",
            color = ChromeAccent,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun ModelChip(model: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(9.dp))
            .background(
                if (selected) ChromeAccent.copy(alpha = 0.16f) else ChromeOmniboxBg
            )
            .border(
                1.dp,
                if (selected) ChromeAccent.copy(alpha = 0.55f) else Color.Transparent,
                RoundedCornerShape(9.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(5.dp)
                    .clip(CircleShape)
                    .background(ChromeAccent)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = model,
            color = if (selected) ChromeAccent else ChromeHintColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 220.dp)
        )
    }
}

@Composable
private fun SettingsRow(title: String, subtitle: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(AddCardBg)
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(ChromeOmniboxBg),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = null,
                tint = ChromeHintColor,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, color = ChromeTextColor, fontSize = 14.sp)
            Text(text = subtitle, color = ChromeHintColor, fontSize = 12.sp)
        }
        Icon(
            Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = ChromeHintColor,
            modifier = Modifier.size(20.dp)
        )
    }
}

private fun hostOf(baseUrl: String): String {
    if (baseUrl.isBlank()) return "custom endpoint"
    return runCatching {
        java.net.URI(baseUrl).host ?: baseUrl
    }.getOrDefault(baseUrl)
}

// ---------------------------------------------------------------------------
// Settings: add / edit provider
// ---------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderEditorScreen(
    initial: AiProvider?,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    val startType = initial?.type ?: AiProviderType.GEMINI
    var type by remember { mutableStateOf(startType) }
    var name by remember { mutableStateOf(initial?.name ?: startType.label) }
    var baseUrl by remember {
        mutableStateOf(initial?.baseUrl ?: startType.defaultBaseUrl)
    }
    var apiKey by remember { mutableStateOf(initial?.apiKey ?: "") }
    var models by remember {
        mutableStateOf(initial?.models ?: startType.defaultModels)
    }
    var activeModel by remember {
        mutableStateOf(
            initial?.resolvedModel
                ?: startType.defaultModels.firstOrNull().orEmpty()
        )
    }
    var newModel by remember { mutableStateOf("") }
    var showKey by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var thinking by remember { mutableStateOf(initial?.thinkingLevel ?: ThinkingLevel.MEDIUM) }
    var fetching by remember { mutableStateOf(false) }
    var fetched by remember { mutableStateOf<List<String>?>(null) }
    var fetchError by remember { mutableStateOf<String?>(null) }
    var modelFilter by remember { mutableStateOf("") }
    var autoFetchDone by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun runFetch() {
        if (fetching) return
        fetching = true
        fetchError = null
        scope.launch {
            ModelFetcher.fetch(type, baseUrl.trim(), apiKey.trim())
                .onSuccess { list ->
                    fetched = list
                    if (models.isEmpty() && list.isNotEmpty()) {
                        models = listOf(list.first())
                        activeModel = list.first()
                    }
                }
                .onFailure { failure ->
                    fetchError = failure.message ?: "Could not fetch models."
                }
            fetching = false
        }
    }

    LaunchedEffect(initial?.id) {
        // Opening an existing provider fetches its live model list once.
        val saved = initial
        if (saved != null && saved.apiKey.isNotBlank() && !autoFetchDone) {
            autoFetchDone = true
            runFetch()
        }
    }

    LaunchedEffect(apiKey, type) {
        // New provider: once a full-looking key is pasted, fetch its models
        // automatically instead of making the user hunt for the button.
        if (autoFetchDone || apiKey.trim().length < 20) return@LaunchedEffect
        delay(900)
        autoFetchDone = true
        runFetch()
    }

    fun addModels() {
        val parts = newModel.split(',', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return
        models = (models + parts).distinct()
        if (activeModel.isBlank()) activeModel = parts.first()
        newModel = ""
    }

    fun save() {
        val cleanModels = models.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val cleanBase = baseUrl.trim().ifBlank { type.defaultBaseUrl }
        error = when {
            name.isBlank() -> "Give this provider a name."
            cleanBase.isBlank() -> "Base URL is required."
            type != AiProviderType.CUSTOM && apiKey.isBlank() ->
                "API key is required for ${type.label}."
            cleanModels.isEmpty() -> "Add at least one model."
            else -> null
        }
        if (error != null) return

        val wasEmpty = AiProviderStore.all().isEmpty()
        val provider = AiProvider(
            id = initial?.id ?: AiProviderStore.newId(),
            typeKey = type.name,
            name = name.trim(),
            baseUrl = cleanBase,
            apiKey = apiKey.trim(),
            models = cleanModels,
            activeModel = activeModel.takeIf { it in cleanModels } ?: cleanModels.first(),
            thinkingKey = thinking.name
        )
        AiProviderStore.upsert(provider)
        if (wasEmpty) AiProviderStore.setActiveProvider(provider.id)
        onDone()
    }

    Box(modifier = Modifier.fillMaxSize().background(ChromeToolbarBg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            SettingsTopBar(
                title = if (initial == null) "Add provider" else "Edit provider",
                onBack = onDismiss
            ) {
                TextButton(onClick = { save() }) {
                    Text("Save", color = ChromeAccent, fontWeight = FontWeight.Medium)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                FieldLabel("Provider type", null)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProviderType.entries.forEach { candidate ->
                        TypePill(
                            label = candidate.label,
                            selected = candidate == type
                        ) {
                            if (candidate != type) {
                                val previous = type
                                type = candidate
                                if (initial == null) name = candidate.label
                                // Keep a custom URL the user typed, but swap a
                                // preset URL that belonged to the old type.
                                if (baseUrl.isBlank() || baseUrl == previous.defaultBaseUrl) {
                                    baseUrl = candidate.defaultBaseUrl
                                }
                                if (models == previous.defaultModels) {
                                    models = candidate.defaultModels
                                    activeModel = candidate.defaultModels.firstOrNull().orEmpty()
                                }
                                autoFetchDone = false
                            }
                        }
                    }
                }

                SettingsTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = "Display name",
                    placeholder = "e.g. My Gemini"
                )

                SettingsTextField(
                    value = baseUrl,
                    onValueChange = { baseUrl = it },
                    label = "Base URL",
                    placeholder = "https://api.openai.com/v1",
                    keyboardType = KeyboardType.Uri
                )

                SettingsTextField(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    label = "API key",
                    placeholder = if (type == AiProviderType.CUSTOM) {
                        "Optional for local servers"
                    } else {
                        "Paste your ${type.label} key"
                    },
                    password = !showKey,
                    trailing = {
                        IconButton(onClick = { showKey = !showKey }) {
                            Icon(
                                imageVector = if (showKey) {
                                    Icons.Filled.VisibilityOff
                                } else {
                                    Icons.Filled.Visibility
                                },
                                contentDescription = if (showKey) "Hide key" else "Show key",
                                tint = ChromeHintColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                )

                FieldLabel("Models", "${models.size} added")
                if (models.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        models.forEach { model ->
                            EditableModelChip(
                                model = model,
                                selected = model == activeModel,
                                onSelect = { activeModel = model },
                                onRemove = {
                                    models = models.filterNot { it == model }
                                    if (activeModel == model) {
                                        activeModel = models.firstOrNull().orEmpty()
                                    }
                                }
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(ChromeAccent.copy(alpha = 0.12f))
                            .border(1.dp, ChromeAccent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                            .clickable(enabled = !fetching) { runFetch() }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (fetching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = ChromeAccent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = ChromeAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = if (fetching) {
                                "Fetching from API…"
                            } else {
                                "Fetch models from API"
                            },
                            color = ChromeTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                fetchError?.let {
                    Text(text = it, color = DangerRed, fontSize = 12.sp)
                }

                val fetchedModels = fetched.orEmpty()
                val available = fetchedModels
                    .filterNot { it in models }
                    .filter { modelFilter.isBlank() || it.contains(modelFilter.trim(), true) }
                if (fetchedModels.isNotEmpty()) {
                    FieldLabel(
                        "Available on your key",
                        if (available.size > 40) "40 of ${available.size}" else "${available.size}"
                    )
                    if (fetchedModels.size > 8) {
                        SettingsTextField(
                            value = modelFilter,
                            onValueChange = { modelFilter = it },
                            label = "Filter models",
                            placeholder = "e.g. flash, gpt-4o, deepseek"
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        available.take(40).forEach { candidate ->
                            SuggestionChip(candidate) {
                                models = (models + candidate).distinct()
                                activeModel = candidate
                            }
                        }
                    }
                    if (available.isEmpty()) {
                        Text(
                            text = if (fetchedModels.isEmpty()) "" else "Every fetched model is already added.",
                            color = ChromeHintColor,
                            fontSize = 12.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    SettingsTextField(
                        value = newModel,
                        onValueChange = { newModel = it },
                        label = "Add model",
                        placeholder = "model-id",
                        modifier = Modifier.weight(1f),
                        imeAction = ImeAction.Done,
                        onDone = { addModels() }
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    IconButton(
                        onClick = { addModels() },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(ChromeAccent)
                    ) {
                        Icon(
                            Icons.Filled.Add,
                            contentDescription = "Add model",
                            tint = ChromeToolbarBg
                        )
                    }
                }

                val suggestions = type.defaultModels.filterNot { it in models }
                if (suggestions.isNotEmpty()) {
                    FieldLabel("Suggestions", null)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        suggestions.forEach { suggestion ->
                            SuggestionChip(suggestion) {
                                models = models + suggestion
                                if (activeModel.isBlank()) activeModel = suggestion
                            }
                        }
                    }
                }

                FieldLabel("Reasoning depth", thinking.label)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThinkingLevel.entries.forEach { level ->
                        TypePill(label = level.label, selected = level == thinking) {
                            thinking = level
                        }
                    }
                }
                Text(
                    text = "Used by models that support thinking (Gemini 2.5, o-series, " +
                        "DeepSeek R1, OpenRouter reasoners). Other models just get a depth hint.",
                    color = ChromeHintColor,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )

                error?.let {
                    Text(text = it, color = DangerRed, fontSize = 13.sp)
                }

                if (initial != null) {
                    OutlinedButton(
                        onClick = { confirmDelete = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = DangerRed
                        ),
                        border = BorderStroke(1.dp, DangerRed.copy(alpha = 0.5f))
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Delete provider")
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }

    if (confirmDelete && initial != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${initial.name}?") },
            text = { Text("Its API key and model list will be removed from this device.") },
            confirmButton = {
                TextButton(onClick = {
                    AiProviderStore.delete(initial.id)
                    confirmDelete = false
                    onDone()
                }) {
                    Text("Delete", color = DangerRed)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FieldLabel(title: String, trailing: String?) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = title,
            color = ChromeTextColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        if (trailing != null) {
            Text(text = trailing, color = ChromeHintColor, fontSize = 12.sp)
        }
    }
}

@Composable
private fun TypePill(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(
                if (selected) ChromeAccent.copy(alpha = 0.18f) else ChromeOmniboxBg
            )
            .border(
                1.dp,
                if (selected) ChromeAccent.copy(alpha = 0.6f) else ChromeDivider,
                RoundedCornerShape(20.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            color = if (selected) ChromeAccent else ChromeTextColor,
            fontSize = 13.sp
        )
    }
}

@Composable
private fun EditableModelChip(
    model: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) ChromeAccent.copy(alpha = 0.16f) else ChromeOmniboxBg
            )
            .border(
                1.dp,
                if (selected) ChromeAccent.copy(alpha = 0.6f) else ChromeDivider,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onSelect)
            .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = model,
            color = if (selected) ChromeAccent else ChromeTextColor,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 190.dp)
        )
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Filled.Close,
                contentDescription = "Remove $model",
                tint = ChromeHintColor,
                modifier = Modifier.size(13.dp)
            )
        }
    }
}

@Composable
private fun SuggestionChip(model: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .border(1.dp, ChromeDivider, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            Icons.Filled.Add,
            contentDescription = null,
            tint = ChromeHintColor,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = model,
            color = ChromeHintColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.widthIn(max = 200.dp)
        )
    }
}

@Composable
private fun SettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String = "",
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    password: Boolean = false,
    onDone: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = ChromeTextColor,
        unfocusedTextColor = ChromeTextColor,
        cursorColor = ChromeAccent,
        focusedBorderColor = ChromeAccent,
        unfocusedBorderColor = ChromeDivider,
        focusedLabelColor = ChromeAccent,
        unfocusedLabelColor = ChromeHintColor,
        focusedPlaceholderColor = ChromeHintColor.copy(alpha = 0.7f),
        unfocusedPlaceholderColor = ChromeHintColor.copy(alpha = 0.7f),
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent,
        focusedTrailingIconColor = ChromeTextColor,
        unfocusedTrailingIconColor = ChromeHintColor
    )

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = colors,
        visualTransformation = if (password) {
            PasswordVisualTransformation()
        } else {
            VisualTransformation.None
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        trailingIcon = trailing
    )
}
