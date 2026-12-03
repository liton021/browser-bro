package com.browserbro.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.browserbro.app.ai.AiProvider
import com.browserbro.app.ai.AiProviderStore
import com.browserbro.app.ai.AiProviderType
import com.browserbro.app.ai.ModelFetcher
import com.browserbro.app.ai.ThinkingLevel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * First-run Cosmos setup, faithfully matching the approved web prototype:
 * Welcome/name -> provider and model setup -> completion -> browser home.
 */
@Composable
fun OnboardingScreen(onComplete: (String) -> Unit) {
    var step by rememberSaveable { mutableStateOf(0) }
    var userName by rememberSaveable { mutableStateOf("") }
    var provider by remember { mutableStateOf<AiProvider?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(CosmosBg)
            .imePadding()
    ) {
        OnboardingMasthead()

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 21.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(15.dp))
            when (step) {
                0 -> WelcomeStep(
                    onNext = {
                        userName = it
                        step = 1
                    }
                )
                1 -> ProviderSetupStep(
                    initial = provider,
                    onBack = { step = 0 },
                    onNext = {
                        provider = it
                        step = 2
                    }
                )
                2 -> AllSetStep(
                    name = userName,
                    provider = provider,
                    onEdit = { step = 1 },
                    onStart = {
                        provider?.let {
                            AiProviderStore.upsert(it)
                            AiProviderStore.setActiveProvider(it.id)
                        }
                        onComplete(userName)
                    }
                )
            }
            Spacer(modifier = Modifier.height(25.dp))
        }

        OnboardingFooter()
    }
}

@Composable
private fun OnboardingMasthead() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(63.dp)
            .padding(horizontal = 21.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CosmosMark(size = 30.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "Cosmos",
            color = CosmosText,
            fontFamily = DmSansFamily,
            fontSize = 20.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.75).sp
        )
        Spacer(modifier = Modifier.weight(1f))
        SetupPill()
    }
}

@Composable
private fun OnboardingFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(57.dp)
            .border(1.dp, Color(0xFF303332))
            .padding(horizontal = 21.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CosmosMark(size = 15.dp)
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "COSMOS • AI-FIRST BROWSER",
            color = CosmosHint,
            fontFamily = DmSansFamily,
            fontSize = 8.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.9.sp
        )
        Spacer(modifier = Modifier.weight(1f))
        Icon(
            imageVector = Icons.Filled.Lock,
            contentDescription = null,
            tint = CosmosMuted,
            modifier = Modifier.size(12.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = "PRIVATE • ON DEVICE",
            color = CosmosMuted,
            fontFamily = DmSansFamily,
            fontSize = 9.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun WelcomeStep(onNext: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingProgress(step = 1)
        Spacer(modifier = Modifier.height(15.dp))
        CosmosPlanet()
        Spacer(modifier = Modifier.height(11.dp))
        StepHeading(plain = "Welcome to ", accent = "Cosmos.")
        Text(
            text = "An AI-first browser, made personal. Let’s set up your corner of the universe.",
            color = CosmosMuted,
            fontFamily = DmSansFamily,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 9.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp)
        ) {
            FieldLabel(text = "What should we call you?")
            Spacer(modifier = Modifier.height(9.dp))
            CosmosInput(
                value = name,
                onValueChange = { name = it },
                placeholder = "Your name",
                leadingIcon = Icons.Filled.Person,
                imeAction = ImeAction.Next,
                onAction = { if (name.isNotBlank()) onNext(name.trim()) },
                large = true
            )
            Spacer(modifier = Modifier.height(13.dp))
            CosmosPrimaryButton(
                text = "Continue",
                enabled = name.isNotBlank(),
                onClick = { onNext(name.trim()) }
            )
            CosmosQuietButton(
                text = "Skip for now",
                onClick = { onNext("") },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProviderSetupStep(
    initial: AiProvider?,
    onBack: () -> Unit,
    onNext: (AiProvider) -> Unit
) {
    val startType = initial?.type ?: AiProviderType.GEMINI
    var type by remember(initial?.id) { mutableStateOf(startType) }
    var name by remember(initial?.id) { mutableStateOf(initial?.name ?: startType.label) }
    var baseUrl by remember(initial?.id) {
        mutableStateOf(initial?.baseUrl ?: startType.defaultBaseUrl)
    }
    var apiKey by remember(initial?.id) { mutableStateOf(initial?.apiKey ?: "") }
    var showKey by remember(initial?.id) { mutableStateOf(false) }
    var models by remember(initial?.id) { mutableStateOf(initial?.models ?: emptyList()) }
    var activeModel by remember(initial?.id) {
        mutableStateOf(initial?.resolvedModel.orEmpty())
    }
    var fetched by remember(initial?.id) { mutableStateOf<List<String>>(emptyList()) }
    var fetching by remember(initial?.id) { mutableStateOf(false) }
    var fetchError by remember(initial?.id) { mutableStateOf<String?>(null) }
    var modelFilter by remember(initial?.id) { mutableStateOf("") }
    var autoFetchDone by remember(initial?.id) { mutableStateOf(false) }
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
                .onFailure { fetchError = it.message ?: "Could not fetch models." }
            fetching = false
        }
    }

    LaunchedEffect(apiKey, type) {
        if (autoFetchDone || apiKey.trim().length < 20) return@LaunchedEffect
        delay(900)
        autoFetchDone = true
        runFetch()
    }

    val canContinue = name.isNotBlank() && baseUrl.isNotBlank() &&
        (type == AiProviderType.CUSTOM || apiKey.isNotBlank()) && models.isNotEmpty()

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingProgress(step = 2)
        Box(
            modifier = Modifier
                .padding(top = 16.dp, bottom = 16.dp)
                .size(58.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(1.dp, Color(0xFF3B4C65), RoundedCornerShape(18.dp))
                .background(Color(0xFF252E3B)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFA5C6FC),
                modifier = Modifier.size(27.dp)
            )
        }
        StepHeading(plain = "Connect your ", accent = "AI.", small = true)
        Text(
            text = "Choose a provider and paste your API key. Your credentials stay on this device.",
            color = CosmosMuted,
            fontFamily = DmSansFamily,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 9.dp)
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 25.dp)
        ) {
            FieldLabel(text = "Choose a provider")
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                AiProviderType.entries.forEach { candidate ->
                    CosmosChip(
                        text = candidate.label,
                        selected = candidate == type,
                        onClick = {
                            if (candidate != type) {
                                val previous = type
                                type = candidate
                                if (name == previous.label) name = candidate.label
                                if (baseUrl.isBlank() || baseUrl == previous.defaultBaseUrl) {
                                    baseUrl = candidate.defaultBaseUrl
                                }
                                models = emptyList()
                                activeModel = ""
                                fetched = emptyList()
                                fetchError = null
                                autoFetchDone = false
                            }
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 15.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .border(1.dp, CosmosLine, RoundedCornerShape(14.dp))
                    .background(CosmosEditorBg)
                    .padding(13.dp)
            ) {
                FieldLabel(text = "Display name")
                Spacer(modifier = Modifier.height(6.dp))
                CosmosInput(
                    value = name,
                    onValueChange = { name = it },
                    placeholder = "e.g. My Gemini"
                )
                Spacer(modifier = Modifier.height(11.dp))
                FieldLabel(text = "Base URL")
                Spacer(modifier = Modifier.height(6.dp))
                CosmosInput(
                    value = baseUrl,
                    onValueChange = {
                        baseUrl = it
                        autoFetchDone = false
                    },
                    placeholder = "https://api.openai.com/v1",
                    keyboardType = KeyboardType.Uri
                )
                Spacer(modifier = Modifier.height(11.dp))
                FieldLabel(
                    text = "API key",
                    optional = if (type == AiProviderType.CUSTOM) "Optional" else null
                )
                Spacer(modifier = Modifier.height(6.dp))
                CosmosInput(
                    value = apiKey,
                    onValueChange = { apiKey = it },
                    placeholder = if (type == AiProviderType.CUSTOM) {
                        "Optional for local servers"
                    } else {
                        "Paste your ${type.label} key"
                    },
                    leadingIcon = Icons.Filled.Lock,
                    password = !showKey,
                    trailingIcon = if (showKey) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    onTrailingClick = { showKey = !showKey }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFF3D5068), RoundedCornerShape(8.dp))
                            .background(Color(0xFF262E36))
                            .clickable(
                                enabled = !fetching && baseUrl.isNotBlank() &&
                                    (type == AiProviderType.CUSTOM || apiKey.isNotBlank())
                            ) { runFetch() }
                            .padding(horizontal = 11.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (fetching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                color = CosmosAccent,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Filled.Refresh,
                                contentDescription = null,
                                tint = Color(0xFFC5D9FA),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (fetching) "Fetching…" else "Fetch models",
                            color = Color(0xFFC5D9FA),
                            fontFamily = DmSansFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (type.defaultModels.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(14.dp))
                        Text(
                            text = "Use suggested models",
                            color = CosmosMuted,
                            fontFamily = DmSansFamily,
                            fontSize = 12.sp,
                            textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                            modifier = Modifier.clickable {
                                models = type.defaultModels
                                activeModel = type.defaultModels.first()
                                fetchError = null
                            }
                        )
                    }
                }

                Text(
                    text = "Your key is used only to contact this provider and is stored locally.",
                    color = Color(0xFFA4ADA9),
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    modifier = Modifier.padding(top = 8.dp)
                )
                fetchError?.let {
                    Text(
                        text = it,
                        color = CosmosDanger,
                        fontFamily = DmSansFamily,
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                if (models.isNotEmpty() || fetched.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(15.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(CosmosLine)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FieldLabel(text = "Models", optional = "${models.size} selected")
                    Spacer(modifier = Modifier.height(9.dp))
                    if (fetched.size > 8) {
                        CosmosInput(
                            value = modelFilter,
                            onValueChange = { modelFilter = it },
                            placeholder = "Filter models",
                            leadingIcon = Icons.Filled.Search,
                            compact = true
                        )
                        Spacer(modifier = Modifier.height(9.dp))
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        models.forEach { model ->
                            CosmosChip(
                                text = model,
                                selected = model == activeModel,
                                onClick = { activeModel = model }
                            )
                        }
                        fetched
                            .filterNot { it in models }
                            .filter { modelFilter.isBlank() || it.contains(modelFilter.trim(), true) }
                            .take(40)
                            .forEach { candidate ->
                                CosmosChip(
                                    text = candidate,
                                    selected = false,
                                    onClick = {
                                        models = (models + candidate).distinct()
                                        activeModel = candidate
                                    }
                                )
                            }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 15.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(73.dp)
                        .height(51.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, CosmosLine, RoundedCornerShape(10.dp))
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = CosmosMuted,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Back",
                            color = CosmosMuted,
                            fontFamily = DmSansFamily,
                            fontSize = 13.sp
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f)) {
                    CosmosPrimaryButton(
                        text = "Continue",
                        enabled = canContinue,
                        onClick = {
                            val cleanModels = models.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                            onNext(
                                AiProvider(
                                    id = initial?.id ?: AiProviderStore.newId(),
                                    typeKey = type.name,
                                    name = name.trim(),
                                    baseUrl = baseUrl.trim().ifBlank { type.defaultBaseUrl },
                                    apiKey = apiKey.trim(),
                                    models = cleanModels,
                                    activeModel = activeModel.takeIf { it in cleanModels }
                                        ?: cleanModels.first(),
                                    thinkingKey = initial?.thinkingKey ?: ThinkingLevel.MEDIUM.name
                                )
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun AllSetStep(
    name: String,
    provider: AiProvider?,
    onEdit: () -> Unit,
    onStart: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        OnboardingProgress(step = 3)
        Box(
            modifier = Modifier
                .padding(top = 18.dp, bottom = 13.dp)
                .size(190.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(177.dp)
                    .border(1.dp, Color(0x268AB4F8), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(147.dp)
                    .border(1.dp, Color(0x388AB4F8), CircleShape)
            )
            Box(
                modifier = Modifier
                    .size(102.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color(0xFF597BAA), CircleShape)
                    .background(Color(0xFF253346)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Setup complete",
                    tint = Color(0xFFA8C9FF),
                    modifier = Modifier.size(48.dp)
                )
            }
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFA7C8FF),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 28.dp, end = 19.dp)
                    .size(17.dp)
            )
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = Color(0xFFA7C8FF).copy(alpha = 0.7f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(bottom = 30.dp, start = 19.dp)
                    .size(14.dp)
            )
        }
        StepHeading(
            plain = if (name.isBlank()) "You’re ready" else "You’re ready, ",
            accent = if (name.isBlank()) "." else "$name."
        )
        Text(
            text = "Your universe is configured. Time to explore the web with Cosmos.",
            color = CosmosMuted,
            fontFamily = DmSansFamily,
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 9.dp)
        )
        if (provider != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, CosmosLine, RoundedCornerShape(10.dp))
                    .background(CosmosTileBg)
                    .padding(13.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = provider.name,
                    color = Color(0xFFDCE4E9),
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "  •  ",
                    color = Color(0xFF7C9BC9),
                    fontSize = 12.sp
                )
                Text(
                    text = provider.resolvedModel,
                    color = Color(0xFFA8AFAB),
                    fontFamily = DmSansFamily,
                    fontSize = 12.sp
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 26.dp)
        ) {
            CosmosPrimaryButton(text = "Start browsing", enabled = true, onClick = onStart)
            CosmosQuietButton(
                text = "Edit provider",
                onClick = onEdit,
                modifier = Modifier.align(Alignment.CenterHorizontally)
            )
        }
    }
}

@Composable
private fun StepHeading(plain: String, accent: String, small: Boolean = false) {
    Text(
        text = cosmosHeading(plain, accent),
        fontFamily = NewsreaderFamily,
        fontSize = if (small) 42.sp else 44.sp,
        lineHeight = if (small) 43.sp else 44.sp,
        fontWeight = FontWeight.Normal,
        letterSpacing = (-1.8).sp,
        textAlign = TextAlign.Center
    )
}

@Composable
private fun FieldLabel(text: String, optional: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = text,
            color = Color(0xFFDCE1DC),
            fontFamily = DmSansFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold
        )
        optional?.let {
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = it,
                color = CosmosHint,
                fontFamily = DmSansFamily,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CosmosInput(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
    onTrailingClick: (() -> Unit)? = null,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Done,
    onAction: () -> Unit = {},
    large: Boolean = false,
    compact: Boolean = false
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(
                when {
                    large -> 54.dp
                    compact -> 37.dp
                    else -> 46.dp
                }
            )
            .clip(RoundedCornerShape(if (large) 12.dp else 10.dp))
            .border(
                1.dp,
                Color(0xFF3B4140),
                RoundedCornerShape(if (large) 12.dp else 10.dp)
            )
            .background(CosmosTileBg)
            .padding(horizontal = if (large) 15.dp else 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        leadingIcon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                tint = Color(0xFF8D979A),
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = TextStyle(
                color = CosmosText,
                fontFamily = DmSansFamily,
                fontSize = if (large) 15.sp else 14.sp
            ),
            cursorBrush = SolidColor(CosmosAccent),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = imeAction),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                onDone = { onAction() },
                onNext = { onAction() },
                onSearch = { onAction() },
                onGo = { onAction() }
            ),
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = placeholder,
                            color = CosmosHint,
                            fontFamily = DmSansFamily,
                            fontSize = if (large) 15.sp else 14.sp,
                            maxLines = 1
                        )
                    }
                    inner()
                }
            }
        )
        trailingIcon?.let {
            Spacer(modifier = Modifier.width(7.dp))
            Icon(
                imageVector = it,
                contentDescription = if (password) "Show key" else "Hide key",
                tint = Color(0xFFB1B9BD),
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onTrailingClick?.invoke() }
                    .padding(4.dp)
            )
        }
    }
}

@Composable
private fun CosmosPrimaryButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(51.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(if (enabled) CosmosAccent else Color(0xFF7795C0))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = if (enabled) Color(0xFF12213A) else Color(0xFF172439),
            fontFamily = DmSansFamily,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Icon(
            imageVector = Icons.Filled.ArrowForward,
            contentDescription = null,
            tint = if (enabled) Color(0xFF12213A) else Color(0xFF172439),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 15.dp)
                .size(18.dp)
        )
    }
}

@Composable
private fun CosmosQuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        color = Color(0xFFA6AEAA),
        fontFamily = DmSansFamily,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        modifier = modifier
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp)
    )
}

@Composable
private fun CosmosChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(30.dp))
            .border(
                1.dp,
                if (selected) Color(0xFF7699CC) else Color(0xFF383E3E),
                RoundedCornerShape(30.dp)
            )
            .background(if (selected) Color(0xFF2A3B52) else Color(0xFF212323))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Filled.Check,
                contentDescription = null,
                tint = Color(0xFFA7C8FF),
                modifier = Modifier.size(13.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = text,
            color = if (selected) Color(0xFFD5E6FF) else Color(0xFFC3CAC7),
            fontFamily = DmSansFamily,
            fontSize = 12.sp
        )
    }
}
