package me.rerere.rikkahub.ui.pages.setting

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingToolbarDefaults.ScreenOffset
import androidx.compose.material3.FloatingToolbarDefaults.floatingToolbarVerticalNestedScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Add01
import me.rerere.hugeicons.stroke.ArrowDown01
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Delete01
import me.rerere.hugeicons.stroke.Tools
import me.rerere.rikkahub.R
import me.rerere.rikkahub.data.ai.mcp.McpServerConfig
import me.rerere.rikkahub.data.ai.mcp.buildMcpToolName
import me.rerere.rikkahub.subagent.SUBAGENT_FORBIDDEN_TOOLS
import me.rerere.rikkahub.subagent.SUBAGENT_READ_TOOLS
import me.rerere.rikkahub.subagent.SubAgentCapability
import me.rerere.rikkahub.subagent.SubAgentProfile
import me.rerere.rikkahub.ui.components.ai.ModelSelector
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.FormItem
import me.rerere.rikkahub.ui.components.ui.Tag
import me.rerere.rikkahub.ui.components.ui.TagType
import me.rerere.rikkahub.ui.hooks.useEditState
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel

/**
 * #36: named sub-agent profiles - a name, description, custom system prompt and model,
 * so `subagent_dispatch` can be given a profile NAME instead of a model uuid. List/add/edit/
 * delete, mirroring the Lorebook/ModeInjection tabs in PromptPage. Model selection reuses the
 * shared [ModelSelector] component rather than a new picker.
 */
@Composable
fun SettingSubAgentsPage(vm: SettingVM = koinViewModel()) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profiles = settings.subAgents
    var expanded by rememberSaveable { mutableStateOf(true) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val editState = useEditState<SubAgentProfile> { edited ->
        vm.updateSettings { current ->
            val index = current.subAgents.indexOfFirst { it.id == edited.id }
            val updated = if (index >= 0) {
                current.subAgents.toMutableList().apply { set(index, edited) }
            } else {
                current.subAgents + edited
            }
            current.copy(subAgents = updated)
        }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.setting_sub_agents_page_title)) },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = CustomColors.topBarColors.containerColor,
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .floatingToolbarVerticalNestedScroll(
                        expanded = expanded,
                        onExpand = { expanded = true },
                        onCollapse = { expanded = false },
                    ),
                contentPadding = innerPadding + PaddingValues(16.dp) + PaddingValues(bottom = 128.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (profiles.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier
                                .fillParentMaxHeight(0.8f)
                                .fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = stringResource(R.string.setting_sub_agents_page_empty),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = stringResource(R.string.setting_sub_agents_page_empty_hint),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            )
                        }
                    }
                } else {
                    items(profiles, key = { it.id }) { profile ->
                        SubAgentProfileCard(
                            profile = profile,
                            providers = settings.providers,
                            onEdit = { editState.open(profile) },
                            onDelete = {
                                vm.updateSettings { current ->
                                    current.copy(subAgents = current.subAgents.filter { it.id != profile.id })
                                }
                            },
                        )
                    }
                }
            }

            HorizontalFloatingToolbar(
                expanded = expanded,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = -ScreenOffset),
            ) {
                Button(onClick = { editState.open(SubAgentProfile()) }) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(HugeIcons.Add01, null)
                        AnimatedVisibility(expanded) {
                            Row {
                                Text(stringResource(R.string.setting_sub_agents_page_add))
                            }
                        }
                    }
                }
            }
        }
    }

    if (editState.isEditing) {
        editState.currentState?.let { state ->
            SubAgentProfileEditSheet(
                profile = state,
                providers = settings.providers,
                mcpServers = settings.mcpServers,
                existingProfiles = profiles,
                onDismiss = { editState.dismiss() },
                onConfirm = { editState.confirm() },
                onEdit = { editState.currentState = it },
            )
        }
    }
}

@Composable
private fun SubAgentProfileCard(
    profile: SubAgentProfile,
    providers: List<ProviderSetting>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val swipeState = rememberSwipeToDismissBoxState()
    val scope = rememberCoroutineScope()
    val hasConfiguredModel = profile.modelId != null || !profile.modelSlug.isNullOrBlank()
    val resolvedModel = remember(profile.modelId, profile.modelSlug, profile.providerId, providers) {
        val enabledProviders = providers.filter { it.enabled }
        val chatModels = enabledProviders.flatMap { it.models }.filter { it.type == ModelType.CHAT || it.type == ModelType.DECISION }
        (if (profile.modelId != null) chatModels.firstOrNull { it.id == profile.modelId } else null)
            ?: (if (profile.providerId != null && !profile.modelSlug.isNullOrBlank()) {
                enabledProviders.firstOrNull { it.id == profile.providerId }?.models
                    ?.firstOrNull { (it.type == ModelType.CHAT || it.type == ModelType.DECISION) && it.modelId.equals(profile.modelSlug, ignoreCase = true) }
            } else null)
            ?: (if (profile.providerId == null && !profile.modelSlug.isNullOrBlank()) {
                val matches = chatModels.filter { it.modelId.equals(profile.modelSlug, ignoreCase = true) }
                if (matches.size == 1) matches[0] else null
            } else null)
    }
    val hasConfiguredSecondaryModel = profile.secondaryModelId != null || !profile.secondaryModelSlug.isNullOrBlank()
    val resolvedSecondaryModel = remember(profile.secondaryModelId, profile.secondaryModelSlug, profile.secondaryProviderId, providers) {
        val enabledProviders = providers.filter { it.enabled }
        val chatModels = enabledProviders.flatMap { it.models }.filter { it.type == ModelType.CHAT || it.type == ModelType.DECISION }
        (if (profile.secondaryModelId != null) chatModels.firstOrNull { it.id == profile.secondaryModelId } else null)
            ?: (if (profile.secondaryProviderId != null && !profile.secondaryModelSlug.isNullOrBlank()) {
                enabledProviders.firstOrNull { it.id == profile.secondaryProviderId }?.models
                    ?.firstOrNull { (it.type == ModelType.CHAT || it.type == ModelType.DECISION) && it.modelId.equals(profile.secondaryModelSlug, ignoreCase = true) }
            } else null)
            ?: (if (profile.secondaryProviderId == null && !profile.secondaryModelSlug.isNullOrBlank()) {
                val matches = chatModels.filter { it.modelId.equals(profile.secondaryModelSlug, ignoreCase = true) }
                if (matches.size == 1) matches[0] else null
            } else null)
    }

    SwipeToDismissBox(
        state = swipeState,
        backgroundContent = {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { scope.launch { swipeState.reset() } }) {
                    Icon(HugeIcons.Cancel01, null)
                }
                FilledIconButton(onClick = {
                    scope.launch {
                        onDelete()
                        swipeState.reset()
                    }
                }) {
                    Icon(HugeIcons.Delete01, stringResource(R.string.setting_sub_agents_page_delete))
                }
            }
        },
        enableDismissFromStartToEnd = false,
    ) {
        Card(
            colors = CardDefaults.cardColors(
                containerColor = CustomColors.listItemColors.containerColor,
            ),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = profile.name.ifEmpty { stringResource(R.string.setting_sub_agents_page_unnamed) },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (profile.description.isNotEmpty()) {
                        Text(
                            text = profile.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (hasConfiguredModel) {
                            if (resolvedModel != null) {
                                Tag(type = TagType.DEFAULT) {
                                    Text(resolvedModel.displayName.ifBlank { resolvedModel.modelId })
                                }
                            } else {
                                Tag(type = TagType.ERROR) {
                                    Text("Stale selection: ${profile.modelSlug ?: profile.modelId}")
                                }
                            }
                        } else {
                            Tag(type = TagType.DEFAULT) {
                                Text("Inherits default model")
                            }
                        }
                        if (hasConfiguredSecondaryModel) {
                            if (resolvedSecondaryModel != null) {
                                Tag(type = TagType.INFO) {
                                    Text("Fallback: ${resolvedSecondaryModel.displayName.ifBlank { resolvedSecondaryModel.modelId }} (fail \u2265 ${profile.maxFailsBeforeSwitch})")
                                }
                            } else {
                                Tag(type = TagType.ERROR) {
                                    Text("Stale fallback: ${profile.secondaryModelSlug ?: profile.secondaryModelId}")
                                }
                            }
                        }
                    }
                    val visibleCapabilities = profile.capabilities.filter {
                        !it.equals(SubAgentCapability.SUBAGENT.wire, ignoreCase = true)
                    }
                    if (visibleCapabilities.isNotEmpty() || profile.tools.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            visibleCapabilities.forEach { cap ->
                                val capTitle = SubAgentCapability.fromWire(cap)?.displayName ?: cap
                                Tag(type = TagType.INFO) { Text(capTitle) }
                            }
                            profile.tools.forEach { tool ->
                                Tag(type = TagType.DEFAULT) { Text(tool) }
                            }
                        }
                    }
                    if (!profile.enabled) {
                        Tag(type = TagType.WARNING) {
                            Text(stringResource(R.string.setting_sub_agents_page_disabled))
                        }
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(HugeIcons.Tools, stringResource(R.string.setting_sub_agents_page_edit))
                }
            }
        }
    }
}

@Composable
private fun SubAgentProfileEditSheet(
    profile: SubAgentProfile,
    providers: List<ProviderSetting>,
    mcpServers: List<McpServerConfig>,
    existingProfiles: List<SubAgentProfile>,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onEdit: (SubAgentProfile) -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val scope = rememberCoroutineScope()
    // Resolution matches profiles by name case-insensitively (SubAgentProfileResolver); saving
    // a second profile with a name that only differs by case would make dispatch ambiguous, so
    // reject it here rather than letting the ambiguity reach the resolver at dispatch time.
    val nameDuplicate = existingProfiles.any {
        it.id != profile.id && it.name.isNotBlank() && it.name.equals(profile.name, ignoreCase = true)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetGesturesEnabled = false,
        dragHandle = {
            IconButton(onClick = {
                scope.launch {
                    sheetState.hide()
                    onDismiss()
                }
            }) {
                Icon(HugeIcons.ArrowDown01, null)
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.setting_sub_agents_page_edit_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedTextField(
                    value = profile.name,
                    onValueChange = { onEdit(profile.copy(name = it)) },
                    label = { Text(stringResource(R.string.setting_sub_agents_page_name)) },
                    singleLine = true,
                    isError = nameDuplicate,
                    supportingText = if (nameDuplicate) {
                        { Text(stringResource(R.string.setting_sub_agents_page_name_duplicate)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )

                OutlinedTextField(
                    value = profile.description,
                    onValueChange = { onEdit(profile.copy(description = it)) },
                    label = { Text(stringResource(R.string.setting_sub_agents_page_description)) },
                    supportingText = { Text(stringResource(R.string.setting_sub_agents_page_description_hint)) },
                    modifier = Modifier.fillMaxWidth(),
                )

                FormItem(
                    label = { Text(stringResource(R.string.setting_sub_agents_page_enabled)) },
                    tail = {
                        Switch(
                            checked = profile.enabled,
                            onCheckedChange = { onEdit(profile.copy(enabled = it)) },
                        )
                    },
                )

                FormItem(
                    label = { Text(stringResource(R.string.setting_sub_agents_page_model)) },
                    description = { Text(stringResource(R.string.setting_sub_agents_page_model_desc)) },
                    content = {
                        val enabledProviders = remember(providers) { providers.filter { it.enabled } }
                        val effectiveModelId = remember(profile.modelId, profile.modelSlug, profile.providerId, enabledProviders) {
                            if (profile.modelId != null && enabledProviders.any { p -> p.models.any { it.id == profile.modelId } }) {
                                profile.modelId
                            } else if (profile.providerId != null && !profile.modelSlug.isNullOrBlank()) {
                                enabledProviders.firstOrNull { it.id == profile.providerId }?.models
                                    ?.firstOrNull { (it.type == ModelType.CHAT || it.type == ModelType.DECISION) && it.modelId.equals(profile.modelSlug, ignoreCase = true) }?.id
                            } else if (profile.providerId == null && !profile.modelSlug.isNullOrBlank()) {
                                val matches = enabledProviders.flatMap { it.models }.filter { (it.type == ModelType.CHAT || it.type == ModelType.DECISION) && it.modelId.equals(profile.modelSlug, ignoreCase = true) }
                                if (matches.size == 1) matches[0].id else null
                            } else {
                                null
                            }
                        }
                        ModelSelector(
                            modelId = effectiveModelId,
                            providers = enabledProviders,
                            type = ModelType.CHAT,
                            allowClear = true,
                            onSelect = { model ->
                                // ModelSelector's clear button calls onSelect(Model()), whose
                                // default modelId is "" - no real model ever has a blank
                                // provider model id, so that's the clear signal.
                                val isCleared = model.modelId.isBlank()
                                val selectedProvider = if (!isCleared) {
                                    enabledProviders.firstOrNull { p -> p.models.any { it.id == model.id } }
                                } else null
                                onEdit(
                                    profile.copy(
                                        modelId = model.id.takeIf { !isCleared },
                                        modelSlug = model.modelId.takeIf { !isCleared },
                                        providerId = selectedProvider?.id.takeIf { !isCleared },
                                    )
                                )
                            },
                        )
                    },
                )

                FormItem(
                    label = { Text(stringResource(R.string.setting_sub_agents_page_secondary_model)) },
                    description = { Text(stringResource(R.string.setting_sub_agents_page_secondary_model_hint)) },
                    content = {
                        val enabledProviders = remember(providers) { providers.filter { it.enabled } }
                        val effectiveSecondaryModelId = remember(profile.secondaryModelId, profile.secondaryModelSlug, profile.secondaryProviderId, enabledProviders) {
                            if (profile.secondaryModelId != null && enabledProviders.any { p -> p.models.any { it.id == profile.secondaryModelId } }) {
                                profile.secondaryModelId
                            } else if (profile.secondaryProviderId != null && !profile.secondaryModelSlug.isNullOrBlank()) {
                                enabledProviders.firstOrNull { it.id == profile.secondaryProviderId }?.models
                                    ?.firstOrNull { (it.type == ModelType.CHAT || it.type == ModelType.DECISION) && it.modelId.equals(profile.secondaryModelSlug, ignoreCase = true) }?.id
                            } else if (profile.secondaryProviderId == null && !profile.secondaryModelSlug.isNullOrBlank()) {
                                val matches = enabledProviders.flatMap { it.models }.filter { (it.type == ModelType.CHAT || it.type == ModelType.DECISION) && it.modelId.equals(profile.secondaryModelSlug, ignoreCase = true) }
                                if (matches.size == 1) matches[0].id else null
                            } else {
                                null
                            }
                        }
                        ModelSelector(
                            modelId = effectiveSecondaryModelId,
                            providers = enabledProviders,
                            type = ModelType.CHAT,
                            allowClear = true,
                            onSelect = { model ->
                                val isCleared = model.modelId.isBlank()
                                val selectedProvider = if (!isCleared) {
                                    enabledProviders.firstOrNull { p -> p.models.any { it.id == model.id } }
                                } else null
                                onEdit(
                                    profile.copy(
                                        secondaryModelId = model.id.takeIf { !isCleared },
                                        secondaryModelSlug = model.modelId.takeIf { !isCleared },
                                        secondaryProviderId = selectedProvider?.id.takeIf { !isCleared },
                                    )
                                )
                            },
                        )
                    },
                )

                if (profile.secondaryModelId != null || !profile.secondaryModelSlug.isNullOrBlank()) {
                    OutlinedTextField(
                        value = profile.maxFailsBeforeSwitch.toString(),
                        onValueChange = { str ->
                            val parsed = str.filter { it.isDigit() }.toIntOrNull() ?: 1
                            onEdit(profile.copy(maxFailsBeforeSwitch = parsed.coerceIn(1, 10)))
                        },
                        label = { Text(stringResource(R.string.setting_sub_agents_page_fails_before_switch)) },
                        supportingText = { Text(stringResource(R.string.setting_sub_agents_page_fails_before_switch_hint)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                    )
                }

                OutlinedTextField(
                    value = profile.systemPrompt,
                    onValueChange = { onEdit(profile.copy(systemPrompt = it)) },
                    label = { Text(stringResource(R.string.setting_sub_agents_page_system_prompt)) },
                    supportingText = { Text(stringResource(R.string.setting_sub_agents_page_system_prompt_hint)) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    minLines = 4,
                )

                FormItem(
                    label = { Text(stringResource(R.string.setting_sub_agents_page_capabilities)) },
                    description = { Text(stringResource(R.string.setting_sub_agents_page_capabilities_desc)) },
                    content = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SubAgentCapability.entries
                                .filter { it != SubAgentCapability.SUBAGENT }
                                .chunked(2)
                                .forEach { rowCaps ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    rowCaps.forEach { cap ->
                                        val selected = profile.capabilities.contains(cap.wire)
                                        Card(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable {
                                                    val newCaps = if (selected) {
                                                        profile.capabilities - cap.wire
                                                    } else {
                                                        profile.capabilities + cap.wire
                                                    }
                                                    onEdit(profile.copy(capabilities = newCaps))
                                                },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = CardDefaults.cardColors(
                                                containerColor = if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                            ),
                                            border = if (selected) {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f))
                                            } else {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                                            },
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                            ) {
                                                Text(
                                                    text = cap.displayName,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    fontWeight = FontWeight.Medium,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .padding(end = 6.dp),
                                                    maxLines = 3,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Switch(
                                                    checked = selected,
                                                    onCheckedChange = { isChecked ->
                                                        val newCaps = if (isChecked) {
                                                            profile.capabilities + cap.wire
                                                        } else {
                                                            profile.capabilities - cap.wire
                                                        }
                                                        onEdit(profile.copy(capabilities = newCaps))
                                                    },
                                                )
                                            }
                                        }
                                    }
                                    if (rowCaps.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    },
                )

                val normalizedTools = remember(profile.tools) {
                    profile.tools
                        .flatMap { it.split(',', ';') }
                        .map { it.trim() }
                        .filter { it.isNotEmpty() && it !in SUBAGENT_FORBIDDEN_TOOLS }
                        .distinct()
                }
                var showToolPickerSheet by remember { mutableStateOf(false) }

                FormItem(
                    label = { Text(stringResource(R.string.setting_sub_agents_page_tools)) },
                    description = { Text(stringResource(R.string.setting_sub_agents_page_tools_hint)) },
                    content = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (normalizedTools.isNotEmpty()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    normalizedTools.forEach { toolName ->
                                        InputChip(
                                            selected = true,
                                            onClick = {
                                                onEdit(profile.copy(tools = normalizedTools - toolName))
                                            },
                                            label = { Text(toolName) },
                                            trailingIcon = {
                                                Icon(
                                                    HugeIcons.Cancel01,
                                                    contentDescription = stringResource(R.string.setting_sub_agents_page_delete),
                                                    modifier = Modifier.size(14.dp),
                                                )
                                            },
                                        )
                                    }
                                }
                            } else {
                                Text(
                                    text = "None selected",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            OutlinedButton(
                                onClick = { showToolPickerSheet = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (normalizedTools.isEmpty()) {
                                        "Select Role Tools"
                                    } else {
                                        "Select Role Tools (${normalizedTools.size} selected)"
                                    }
                                )
                            }
                        }
                    },
                )

                if (showToolPickerSheet) {
                    RoleToolsPickerBottomSheet(
                        selectedTools = normalizedTools,
                        mcpServers = mcpServers,
                        onUpdateTools = { updated -> onEdit(profile.copy(tools = updated)) },
                        onDismiss = { showToolPickerSheet = false },
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.setting_sub_agents_page_cancel))
                }
                TextButton(onClick = onConfirm, enabled = profile.name.isNotBlank() && !nameDuplicate) {
                    Text(stringResource(R.string.setting_sub_agents_page_confirm))
                }
            }
        }
    }
}

private data class RoleToolCategory(
    val title: String,
    val tools: List<String>,
)

@Composable
private fun RoleToolsPickerBottomSheet(
    selectedTools: List<String>,
    mcpServers: List<McpServerConfig>,
    onUpdateTools: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Expanded,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    var searchQuery by remember { mutableStateOf("") }
    var customToolInput by remember { mutableStateOf("") }

    val categories = remember(mcpServers) {
        buildList {
            val sandboxTools = (
                listOf(
                    "workspace_shell",
                    "workspace_read_file",
                    "workspace_write_file",
                    "workspace_edit_file",
                    "workspace_list_files",
                    "workspace_search",
                    "workspace_background_start",
                    "workspace_background_status",
                    "workspace_background_kill",
                ) + SUBAGENT_READ_TOOLS
            ).distinct().sorted()
            add(RoleToolCategory("Workspace & Read", sandboxTools))

            SubAgentCapability.entries
                .filter { it != SubAgentCapability.SUBAGENT }
                .forEach { cap ->
                    val capTools = cap.toolNames
                        .filterNot { it in SUBAGENT_FORBIDDEN_TOOLS }
                        .sorted()
                    if (capTools.isNotEmpty()) {
                        add(RoleToolCategory(cap.displayName, capTools))
                    }
                }

            mcpServers
                .filter { it.commonOptions.enable && it.commonOptions.name.isNotBlank() }
                .forEach { server ->
                    val mcpTools = server.commonOptions.tools
                        .filter { it.enable && it.name.isNotBlank() }
                        .map { tool -> buildMcpToolName(server.id, server.commonOptions.name, tool.name) }
                        .sorted()
                    if (mcpTools.isNotEmpty()) {
                        add(RoleToolCategory("MCP: ${server.commonOptions.name}", mcpTools))
                    }
                }
        }
    }

    val filteredCategories = remember(categories, searchQuery) {
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            categories
        } else {
            categories.mapNotNull { cat ->
                val matching = cat.tools.filter {
                    it.contains(query, ignoreCase = true) || cat.title.contains(query, ignoreCase = true)
                }
                if (matching.isEmpty()) null else cat.copy(tools = matching)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.85f)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(R.string.setting_sub_agents_page_tools),
                style = MaterialTheme.typography.titleLarge,
            )

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                label = { Text("Filter tools") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = customToolInput,
                    onValueChange = { customToolInput = it },
                    label = { Text("Add custom tool(s)") },
                    placeholder = { Text("tool_a, tool_b") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = {
                        val added = customToolInput
                            .split(',', ';')
                            .map { it.trim() }
                            .filter { it.isNotEmpty() && it !in SUBAGENT_FORBIDDEN_TOOLS }
                        if (added.isNotEmpty()) {
                            onUpdateTools((selectedTools + added).distinct())
                        }
                        customToolInput = ""
                    },
                    enabled = customToolInput.isNotBlank(),
                ) {
                    Text(stringResource(R.string.add))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                filteredCategories.forEach { category ->
                    item(key = "header_${category.title}") {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = category.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                    }
                    items(category.tools, key = { "${category.title}_$it" }) { toolName ->
                        val checked = toolName in selectedTools
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val updated = if (checked) {
                                        selectedTools - toolName
                                    } else {
                                        (selectedTools + toolName).distinct()
                                    }
                                    onUpdateTools(updated)
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    val updated = if (isChecked) {
                                        (selectedTools + toolName).distinct()
                                    } else {
                                        selectedTools - toolName
                                    }
                                    onUpdateTools(updated)
                                },
                            )
                            Text(
                                text = toolName,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.setting_sub_agents_page_confirm))
                }
            }
        }
    }
}
