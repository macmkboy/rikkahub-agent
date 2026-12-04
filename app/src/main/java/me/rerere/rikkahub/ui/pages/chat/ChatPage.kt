package me.rerere.rikkahub.ui.pages.chat

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.currentWindowDpSize
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.ui.toast.ToastType
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.rerere.ai.core.MessageRole
import me.rerere.ai.provider.BuiltInTools
import me.rerere.ai.provider.Model
import me.rerere.ai.provider.ModelType
import me.rerere.ai.provider.ProviderSetting
import me.rerere.ai.ui.UIMessagePart
import me.rerere.ai.util.UpstreamContextRegistry
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.LeftToRightListBullet
import me.rerere.hugeicons.stroke.Menu03
import me.rerere.hugeicons.stroke.MessageAdd01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.ai.ContextBudgetPlanner
import me.rerere.rikkahub.data.ai.ContextCompactionPlanner
import me.rerere.rikkahub.data.datastore.Settings
import me.rerere.rikkahub.data.datastore.findModelById
import me.rerere.rikkahub.data.datastore.findProvider
import me.rerere.rikkahub.data.datastore.getAssistantById
import me.rerere.rikkahub.data.datastore.getCompactionContextLength
import me.rerere.rikkahub.data.datastore.getContextCompactionTargetTokens
import me.rerere.rikkahub.data.datastore.getCurrentAssistant
import me.rerere.rikkahub.data.datastore.getCurrentChatModel
import me.rerere.rikkahub.data.datastore.getSelectedASRProvider
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.Conversation
import me.rerere.rikkahub.data.model.getChatModelOf
import me.rerere.rikkahub.data.repository.WorkspaceRepository
import me.rerere.rikkahub.service.ChatError
import me.rerere.rikkahub.subagent.SubAgentEngine
import me.rerere.rikkahub.subagent.SubAgentRegistry
import me.rerere.rikkahub.subagent.SubAgentRun
import me.rerere.rikkahub.subagent.SubAgentStatus
import me.rerere.rikkahub.ui.components.ai.ChatAttachmentPickerActions
import me.rerere.rikkahub.ui.components.ai.ChatInput
import me.rerere.rikkahub.ui.components.ai.FilesPicker
import me.rerere.rikkahub.ui.components.ai.ModelListSheet
import me.rerere.rikkahub.ui.components.ai.SearchMode
import me.rerere.rikkahub.ui.components.ai.rememberModelListState
import me.rerere.rikkahub.data.ai.AgentMode
import me.rerere.rikkahub.data.ai.ConversationAgentMode
import me.rerere.rikkahub.ui.components.ai.completion.SlashCommandCompletionProvider
import me.rerere.rikkahub.ui.components.ai.completion.WorkspaceCompletionProvider
import me.rerere.rikkahub.ui.components.ai.rememberChatAttachmentPickerActions
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.context.LocalToaster
import me.rerere.rikkahub.ui.context.Navigator
import me.rerere.rikkahub.ui.hooks.ChatInputState
import me.rerere.rikkahub.utils.base64Decode
import me.rerere.rikkahub.utils.navigateToChatPage
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject
import org.koin.core.parameter.parametersOf
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

@Composable
fun ChatPage(id: Uuid, text: String?, files: List<Uri>, nodeId: Uuid? = null) {
    val vm: ChatVM = koinViewModel(
        parameters = {
            parametersOf(id.toString())
        }
    )
    val filesManager: FilesManager = koinInject()
    val navController = LocalNavController.current
    val scope = rememberCoroutineScope()

    val setting by vm.settings.collectAsStateWithLifecycle()
    val conversation by vm.conversation.collectAsStateWithLifecycle()
    val loadingJob by vm.conversationJob.collectAsStateWithLifecycle()
    val processingStatus by vm.processingStatus.collectAsStateWithLifecycle()
    val streamHeartbeat by vm.streamHeartbeat.collectAsStateWithLifecycle()
    val currentChatModel by vm.currentChatModel.collectAsStateWithLifecycle()
    val enableWebSearch by vm.enableWebSearch.collectAsStateWithLifecycle()
    val errors by vm.errors.collectAsStateWithLifecycle()

    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val softwareKeyboardController = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current

    // Handle back press when drawer is open
    BackHandler(enabled = drawerState.isOpen) {
        scope.launch {
            drawerState.close()
        }
    }

    // Clear input focus so popup transitions cannot reopen the keyboard.
    LaunchedEffect(drawerState.isOpen) {
        if (drawerState.isOpen) {
            focusManager.clearFocus(force = true)
            softwareKeyboardController?.hide()
        }
    }

    @Suppress("DEPRECATION")  // LocalWindowInfo replaces this in a future Compose bump
    val windowAdaptiveInfo = currentWindowDpSize()
    val isBigScreen =
        windowAdaptiveInfo.width > windowAdaptiveInfo.height && windowAdaptiveInfo.width >= 1100.dp

    // 进入大屏（永久抽屉）模式时重置抽屉状态为关闭，
    // 避免从横屏旋转回竖屏后，模态抽屉残留为打开状态且无法关闭（#1304）
    LaunchedEffect(isBigScreen) {
        if (isBigScreen && drawerState.isOpen) {
            drawerState.close()
        }
    }

    val startVoiceMode = rememberVoiceModeStarter(vm, setting)

    val inputState = vm.inputState

    // 初始化输入状态（处理传入的 files 和 text 参数）
    LaunchedEffect(files, text) {
        if (files.isNotEmpty()) {
            val localFiles = filesManager.createChatFilesByContents(files)
            val contentTypes = files.mapNotNull { file ->
                filesManager.getFileMimeType(file)
            }
            val parts = buildList {
                localFiles.forEachIndexed { index, file ->
                    val type = contentTypes.getOrNull(index)
                    if (type?.startsWith("image/") == true) {
                        add(UIMessagePart.Image(url = file.toString()))
                    } else if (type?.startsWith("video/") == true) {
                        add(UIMessagePart.Video(url = file.toString()))
                    } else if (type?.startsWith("audio/") == true) {
                        add(UIMessagePart.Audio(url = file.toString()))
                    }
                }
            }
            inputState.messageContent = parts
        }
        text?.base64Decode()?.let { decodedText ->
            if (decodedText.isNotEmpty()) {
                inputState.setMessageText(decodedText)
            }
        }
    }

    val chatListState = rememberLazyListState()
    LaunchedEffect(nodeId, conversation.messageNodes.size) {
        if (!vm.chatListInitialized && conversation.messageNodes.isNotEmpty()) {
            if (nodeId != null) {
                val index = conversation.messageNodes.indexOfFirst { it.id == nodeId }
                if (index >= 0) {
                    chatListState.scrollToItem(index)
                }
            } else {
                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
            }
            vm.chatListInitialized = true
        }
    }

    when {
        isBigScreen -> {
            PermanentNavigationDrawer(
                drawerContent = {
                    ChatDrawerContent(
                        navController = navController,
                        current = conversation,
                        vm = vm,
                        settings = setting
                    )
                }
            ) {
                ChatPageContent(
                    onStartVoiceMode = startVoiceMode,
                    inputState = inputState,
                    loadingJob = loadingJob,
                    processingStatus = processingStatus,
                    streamHeartbeat = streamHeartbeat,
                    setting = setting,
                    conversation = conversation,
                    drawerState = drawerState,
                    navController = navController,
                    vm = vm,
                    chatListState = chatListState,
                    enableWebSearch = enableWebSearch,
                    currentChatModel = currentChatModel,
                    bigScreen = true,
                    errors = errors,
                    onDismissError = { vm.dismissError(it) },
                    onClearAllErrors = { vm.clearAllErrors() },
                )
            }
        }

        else -> {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ChatDrawerContent(
                        navController = navController,
                        current = conversation,
                        vm = vm,
                        settings = setting
                    )
                }
            ) {
                ChatPageContent(
                    onStartVoiceMode = startVoiceMode,
                    inputState = inputState,
                    loadingJob = loadingJob,
                    processingStatus = processingStatus,
                    streamHeartbeat = streamHeartbeat,
                    setting = setting,
                    conversation = conversation,
                    drawerState = drawerState,
                    navController = navController,
                    vm = vm,
                    chatListState = chatListState,
                    enableWebSearch = enableWebSearch,
                    currentChatModel = currentChatModel,
                    bigScreen = false,
                    errors = errors,
                    onDismissError = { vm.dismissError(it) },
                    onClearAllErrors = { vm.clearAllErrors() },
                )
            }
            BackHandler(drawerState.isOpen) {
                scope.launch { drawerState.close() }
            }
        }
    }
}

@Composable
private fun ChatPageContent(
    onStartVoiceMode: () -> Unit,
    inputState: ChatInputState,
    loadingJob: Job?,
    processingStatus: String? = null,
    streamHeartbeat: me.rerere.rikkahub.data.ai.watchdog.StreamHeartbeatState? = null,
    setting: Settings,
    bigScreen: Boolean,
    conversation: Conversation,
    drawerState: DrawerState,
    navController: Navigator,
    vm: ChatVM,
    chatListState: LazyListState,
    enableWebSearch: Boolean,
    currentChatModel: Model?,
    errors: List<ChatError>,
    onDismissError: (Uuid) -> Unit,
    onClearAllErrors: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    val context = LocalContext.current
    val workspaceRepository: WorkspaceRepository = koinInject()
    var previewMode by rememberSaveable { mutableStateOf(false) }
    val hazeState = rememberHazeState()
    val assistant = setting.getAssistantById(conversation.assistantId) ?: setting.getCurrentAssistant()
    var showFilesSheet by remember { mutableStateOf(false) }
    var showInspectorSheet by remember { mutableStateOf(false) }
    val subAgentRegistry: SubAgentRegistry = koinInject()
    val subAgentEngine: SubAgentEngine = koinInject()
    val allSubAgentRuns by subAgentRegistry.runs.collectAsStateWithLifecycle()
    val conversationSubAgentRuns = remember(allSubAgentRuns, conversation.id, assistant.id) {
        val convIdStr = conversation.id.toString()
        val asstIdStr = assistant.id.toString()
        allSubAgentRuns.values
            .filter { it.parentChatId == convIdStr || (it.parentChatId == null && it.parentAssistantId == asstIdStr) }
            .sortedByDescending { it.startedAtMs }
    }
    val attachmentPickerActions = rememberChatAttachmentPickerActions(
        inputState = inputState,
        setting = setting,
        onAttachmentAdded = { showFilesSheet = false },
    )
    val activeChatModel = conversation.chatModelId?.let { setting.findModelById(it) }
        ?: setting.getChatModelOf(conversation)
        ?: setting.getCurrentChatModel()
    val errorModelListState = rememberModelListState(
        modelId = activeChatModel?.id,
        providers = setting.providers,
        type = ModelType.CHAT,
    )
    val allowAudioVideoAttachments =
        activeChatModel?.findProvider(setting.providers) is ProviderSetting.Google

    val agentMode by ConversationAgentMode.getFlow(conversation.id).collectAsStateWithLifecycle()
    val completionProviders = remember(assistant.workspaceId, conversation.workspaceCwd, workspaceRepository, agentMode) {
        buildList {
            add(
                SlashCommandCompletionProvider(
                    currentMode = { ConversationAgentMode.get(conversation.id) }
                )
            )
            assistant.workspaceId?.let { workspaceId ->
                add(
                    WorkspaceCompletionProvider(
                        workspaceId = workspaceId.toString(),
                        repository = workspaceRepository,
                        currentCwd = conversation.workspaceCwd,
                    )
                )
            }
        }
    }

    TTSAutoPlay(vm = vm, setting = setting, conversation = conversation)

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        AssistantBackground(setting = setting, modifier = Modifier.hazeSource(hazeState))
        Scaffold(
            topBar = {
                TopBar(
                    settings = setting,
                    conversation = conversation,
                    bigScreen = bigScreen,
                    drawerState = drawerState,
                    previewMode = previewMode,
                    subAgentRuns = conversationSubAgentRuns,
                    onClickInspector = {
                        showInspectorSheet = true
                    },
                    onNewChat = {
                        navigateToChatPage(navController)
                    },
                    onClickMenu = {
                        previewMode = !previewMode
                    },
                )
            },
            bottomBar = {
                val messageQueue by vm.messageQueue.collectAsStateWithLifecycle()
                val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
                ChatInput(
                    onStartVoiceMode = onStartVoiceMode,
                    voiceState = voiceState,
                    onStopVoiceMode = vm.voiceSession::stop,
                    state = inputState,
                    messageQueue = messageQueue,
                    onRemoveQueuedMessage = vm::removeQueuedMessage,
                    onBeginEditQueuedMessage = vm::beginEditQueuedMessage,
                    onFinishEditQueuedMessage = vm::finishEditQueuedMessage,
                    onResumeMessageQueue = vm::resumeMessageQueue,
                    onSteerQueuedMessage = vm::steerQueuedMessage,
                    loading = loadingJob != null,
                    settings = setting,
                    hazeState = hazeState,
                    completionProviders = completionProviders,
                    onCancelClick = {
                        vm.stopGeneration()
                    },
                    onSendClick = {
                        if (currentChatModel == null) {
                            toaster.show(
                                context.getString(R.string.chat_select_model_first),
                                type = ToastType.Error,
                            )
                            return@ChatInput
                        }
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            val contents = inputState.getContents()
                            val textPart = contents.firstOrNull() as? UIMessagePart.Text
                            val rawText = textPart?.text?.trim().orEmpty()

                            // Check slash commands
                            if (contents.size == 1 && textPart != null &&
                                (rawText.equals("/compact", ignoreCase = true) || rawText.startsWith("/compact ", ignoreCase = true))
                            ) {
                                val extraInstructions = rawText.removePrefix("/compact").trim()
                                toaster.show(context.getString(R.string.chat_page_compressing), type = ToastType.Info)
                                inputState.clearInput()
                                scope.launch {
                                    vm.handleCompressContext(
                                        additionalPrompt = extraInstructions,
                                        targetTokens = 1000,
                                        keepRecentMessages = 32,
                                    ).await().fold(
                                        onSuccess = { toaster.show("Conversation history compressed", type = ToastType.Success) },
                                        onFailure = { err -> toaster.show("Compaction failed: ${err.message ?: "Unknown error"}", type = ToastType.Error) },
                                    )
                                }
                                return@ChatInput
                            }
                            if (contents.size == 1 && textPart != null && rawText.equals("/plan", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.PLAN)
                                toaster.show("Switched to Plan mode", type = ToastType.Success)
                                inputState.clearInput()
                                return@ChatInput
                            }
                            if (contents.size == 1 && textPart != null && rawText.equals("/build", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.BUILD)
                                toaster.show("Switched to Build mode", type = ToastType.Success)
                                inputState.clearInput()
                                return@ChatInput
                            }

                            val finalContents = if (textPart != null && rawText.startsWith("/plan ", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.PLAN)
                                toaster.show("Switched to Plan mode", type = ToastType.Success)
                                listOf(UIMessagePart.Text(rawText.removePrefix("/plan ").trim())) + contents.drop(1)
                            } else if (textPart != null && rawText.startsWith("/build ", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.BUILD)
                                toaster.show("Switched to Build mode", type = ToastType.Success)
                                listOf(UIMessagePart.Text(rawText.removePrefix("/build ").trim())) + contents.drop(1)
                            } else {
                                contents
                            }

                            vm.handleMessageSend(finalContents)
                            scope.launch {
                                delay(100.milliseconds)
                                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
                            }
                        }
                        inputState.clearInput()
                    },
                    onSteerClick = {
                        if (currentChatModel == null) {
                            toaster.show(
                                context.getString(R.string.chat_select_model_first),
                                type = ToastType.Error,
                            )
                            return@ChatInput
                        }
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            val contents = inputState.getContents()
                            val textPart = contents.firstOrNull() as? UIMessagePart.Text
                            val rawText = textPart?.text?.trim().orEmpty()

                            // Check slash commands
                            if (contents.size == 1 && textPart != null &&
                                (rawText.equals("/compact", ignoreCase = true) || rawText.startsWith("/compact ", ignoreCase = true))
                            ) {
                                val extraInstructions = rawText.removePrefix("/compact").trim()
                                toaster.show(context.getString(R.string.chat_page_compressing), type = ToastType.Info)
                                inputState.clearInput()
                                scope.launch {
                                    vm.handleCompressContext(
                                        additionalPrompt = extraInstructions,
                                        targetTokens = 1000,
                                        keepRecentMessages = 32,
                                    ).await().fold(
                                        onSuccess = { toaster.show("Conversation history compressed", type = ToastType.Success) },
                                        onFailure = { err -> toaster.show("Compaction failed: ${err.message ?: "Unknown error"}", type = ToastType.Error) },
                                    )
                                }
                                return@ChatInput
                            }
                            if (contents.size == 1 && textPart != null && rawText.equals("/plan", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.PLAN)
                                toaster.show("Switched to Plan mode", type = ToastType.Success)
                                inputState.clearInput()
                                return@ChatInput
                            }
                            if (contents.size == 1 && textPart != null && rawText.equals("/build", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.BUILD)
                                toaster.show("Switched to Build mode", type = ToastType.Success)
                                inputState.clearInput()
                                return@ChatInput
                            }

                            val finalContents = if (textPart != null && rawText.startsWith("/plan ", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.PLAN)
                                toaster.show("Switched to Plan mode", type = ToastType.Success)
                                listOf(UIMessagePart.Text(rawText.removePrefix("/plan ").trim())) + contents.drop(1)
                            } else if (textPart != null && rawText.startsWith("/build ", ignoreCase = true)) {
                                ConversationAgentMode.set(conversation.id, AgentMode.BUILD)
                                toaster.show("Switched to Build mode", type = ToastType.Success)
                                listOf(UIMessagePart.Text(rawText.removePrefix("/build ").trim())) + contents.drop(1)
                            } else {
                                contents
                            }

                            vm.handleMessageSteer(finalContents)
                            scope.launch {
                                delay(100.milliseconds)
                                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
                            }
                        }
                        inputState.clearInput()
                    },
                    onLongSendClick = {
                        if (inputState.isEditing()) {
                            vm.handleMessageEdit(
                                parts = inputState.getContents(),
                                messageId = inputState.editingMessage!!,
                            )
                        } else {
                            vm.handleMessageSend(content = inputState.getContents(), answer = false)
                            scope.launch {
                                chatListState.requestScrollToItem(conversation.currentMessages.size + 5)
                            }
                        }
                        inputState.clearInput()
                    },
                    onUpdateChatModel = vm::setChatModel,
                    onUpdateAssistant = vm::updateAssistant,
                    onMoreClick = {
                        showFilesSheet = true
                    },
                )
            },
            containerColor = Color.Transparent,
        ) { innerPadding ->
            ChatList(
                innerPadding = innerPadding,
                conversation = conversation,
                state = chatListState,
                loading = loadingJob != null,
                processingStatus = processingStatus,
                streamHeartbeat = streamHeartbeat,
                onExtendWatchdog = { vm.extendWatchdog(120) },
                onSwitchModel = { vm.switchToSecondaryModel() },
                onCancelGeneration = { vm.stopGeneration() },
                previewMode = previewMode,
                settings = setting,
                hazeState = hazeState,
                errors = errors,
                onDismissError = onDismissError,
                onClearAllErrors = onClearAllErrors,
                onCompactAndRetryError = { errorId ->
                    onDismissError(errorId)
                    toaster.show(context.getString(R.string.chat_page_compressing), type = ToastType.Info)
                    scope.launch {
                        vm.handleCompressContext(
                            additionalPrompt = "",
                            targetTokens = setting.getContextCompactionTargetTokens(
                                setting.getCompactionContextLength(activeChatModel),
                            ),
                            keepRecentMessages = 32,
                        ).await().fold(
                            onSuccess = {
                                toaster.show("Conversation history compressed", type = ToastType.Success)
                                val lastMsg = conversation.currentMessages.lastOrNull()
                                if (lastMsg != null && lastMsg.role == MessageRole.USER) {
                                    vm.regenerateAtMessage(lastMsg)
                                } else {
                                    vm.handleMessageSend(listOf(UIMessagePart.Text("Continue")))
                                }
                            },
                            onFailure = { err ->
                                toaster.show("Compaction failed: ${err.message ?: "Unknown error"}", type = ToastType.Error)
                            },
                        )
                    }
                },
                onRetryLastTurnError = { errorId ->
                    onDismissError(errorId)
                    val lastMsg = conversation.currentMessages.lastOrNull()
                    if (lastMsg != null && lastMsg.role == MessageRole.USER) {
                        vm.regenerateAtMessage(lastMsg)
                    } else {
                        vm.handleMessageSend(listOf(UIMessagePart.Text("Continue")))
                    }
                },
                onChangeModelError = {
                    errorModelListState.open()
                },
                pauseErrorAutoDismiss = errorModelListState.visible,
                onRegenerate = {
                    vm.regenerateAtMessage(it)
                },
                onEdit = {
                    inputState.editingMessage = it.id
                    inputState.setContents(it.parts)
                },
                onForkMessage = {
                    scope.launch {
                        val fork = vm.forkMessage(message = it)
                        navigateToChatPage(navController, chatId = fork.id)
                    }
                },
                onDelete = {
                    if (loadingJob != null) {
                        vm.showDeleteBlockedWhileGeneratingError()
                    } else {
                        vm.deleteMessage(it)
                    }
                },
                onUpdateMessage = { newNode ->
                    vm.updateConversation(
                        conversation.copy(
                            messageNodes = conversation.messageNodes.map { node ->
                                if (node.id == newNode.id) {
                                    newNode
                                } else {
                                    node
                                }
                            }
                        ))
                    vm.saveConversationAsync()
                },
                onClickSuggestion = { suggestion ->
                    inputState.editingMessage = null
                    inputState.setMessageText(suggestion)
                },
                onTranslate = { message, locale ->
                    vm.translateMessage(message, locale)
                },
                onClearTranslation = { message ->
                    vm.clearTranslationField(message.id)
                },
                onJumpToMessage = { index ->
                    previewMode = false
                    scope.launch {
                        chatListState.requestScrollToItem(index)
                    }
                },
                onToolApproval = { toolCallId, approved, reason, scope, toolName ->
                    vm.handleToolApproval(toolCallId, approved, reason, scope, toolName)
                },
                onToolAnswer = { toolCallId, answer ->
                    vm.handleToolAnswer(toolCallId, answer)
                },
                onRerunTool = { toolCallId ->
                    vm.rerunTool(toolCallId)
                },
                onToggleFavorite = { node ->
                    vm.toggleMessageFavorite(node)
                },
                onConversationSystemPromptChange = { newPrompt ->
                    vm.updateConversation(conversation.copy(customSystemPrompt = newPrompt))
                    vm.saveConversationAsync()
                },
            )
        }

        if (showFilesSheet) {
            ChatFilesPickerSheet(
                inputState = inputState,
                setting = setting,
                conversation = conversation,
                assistant = assistant,
                chatModel = currentChatModel,
                vm = vm,
                attachmentPickerActions = attachmentPickerActions,
                onStartVoiceMode = onStartVoiceMode,
                onDismiss = { showFilesSheet = false },
            )
        }

        ModelListSheet(
            state = errorModelListState,
            onSelect = { selectedModel ->
                if (conversation.title.startsWith("[Sub-agent")) {
                    vm.updateConversation(
                        conversation.copy(
                            chatModelId = selectedModel.id,
                            config = conversation.config?.copy(chatModelId = selectedModel.id),
                        )
                    )
                    vm.saveConversationAsync()
                } else {
                    vm.setChatModel(assistant, selectedModel)
                }
                val label = selectedModel.displayName.ifBlank { selectedModel.modelId }
                toaster.show("Switched model to $label", type = ToastType.Success)
            },
        )

        if (showInspectorSheet) {
            ChatHarnessInspectorSheet(
                conversation = conversation,
                assistant = assistant,
                chatModel = activeChatModel,
                setting = setting,
                subAgentRuns = conversationSubAgentRuns,
                onCancelSubAgent = { runId ->
                    subAgentEngine.cancel(runId)
                },
                onCompactContext = {
                    showInspectorSheet = false
                    toaster.show(context.getString(R.string.chat_page_compressing), type = ToastType.Info)
                    scope.launch {
                        vm.handleCompressContext("", 1000, 32).await().fold(
                            onSuccess = { toaster.show("Conversation history compressed", type = ToastType.Success) },
                            onFailure = { err -> toaster.show("Compaction failed: ${err.message ?: "Unknown error"}", type = ToastType.Error) },
                        )
                    }
                },
                onOpenHarnessSettings = {
                    showInspectorSheet = false
                    navController.navigate(Screen.SettingHarness)
                },
                onDismiss = { showInspectorSheet = false },
            )
        }
    }
}

@Composable
private fun ChatFilesPickerSheet(
    inputState: ChatInputState,
    setting: Settings,
    conversation: Conversation,
    assistant: Assistant,
    chatModel: Model?,
    vm: ChatVM,
    attachmentPickerActions: ChatAttachmentPickerActions,
    onStartVoiceMode: () -> Unit,
    onDismiss: () -> Unit,
) {
    val voiceState by vm.voiceSession.state.collectAsStateWithLifecycle()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var showCompressDialog by remember { mutableStateOf(false) }

    fun dismissAll() {
        showCompressDialog = false
        onDismiss()
    }

    val filesSheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(
        sheetState = filesSheetState,
        onDismissRequest = { dismissAll() },
    ) {
        FilesPicker(
            conversation = conversation,
            assistant = assistant,
            chatModel = chatModel,
            state = inputState,
            mcpManager = vm.mcpManager,
            onCompressContext = vm::handleCompressContext,
            onUpdateAssistant = vm::updateAssistant,
            onUpdateConversation = {
                vm.updateConversation(it)
                vm.saveConversationAsync()
            },
            onUpdateWorkspaceCwd = vm::updateWorkspaceCwd,
            onUpdateSearchMode = { mode ->
                vm.updateSearch(
                    enableWebSearch = mode == SearchMode.LOCAL,
                    builtInSearch = mode == SearchMode.BUILT_IN,
                )
            },
            onUpdateSearchService = { index ->
                vm.updateSettings { it.copy(searchServiceSelected = index) }
            },
            showCompressDialog = showCompressDialog,
            onShowCompressDialogChange = { showCompressDialog = it },
            onDismiss = { dismissAll() },
            onTakePic = attachmentPickerActions.onTakePicture,
            onPickImage = attachmentPickerActions.onPickImage,
            onPickVideo = attachmentPickerActions.onPickVideo,
            onPickAudio = attachmentPickerActions.onPickAudio,
            onPickFile = attachmentPickerActions.onPickFile,
            onSketch = attachmentPickerActions.onSketch,
            onStartVoiceMode = if (
                setting.getSelectedASRProvider()?.supportsServerVadVoiceMode == true &&
                voiceState.phase == VoicePhase.Off
            ) {
                {
                    dismissAll()
                    focusManager.clearFocus(force = true)
                    keyboardController?.hide()
                    onStartVoiceMode()
                }
            } else null,
        )
    }
}

@Composable
private fun TopBar(
    settings: Settings,
    conversation: Conversation,
    drawerState: DrawerState,
    bigScreen: Boolean,
    previewMode: Boolean,
    subAgentRuns: List<SubAgentRun> = emptyList(),
    onClickInspector: () -> Unit = {},
    onClickMenu: () -> Unit,
    onNewChat: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val toaster = LocalToaster.current
    // 与抽屉的 Rename 菜单项共享同一个重命名对话框状态，见 ChatDrawerVM.conversationToRename
    val activity = LocalContext.current as ComponentActivity
    val drawerVm: ChatDrawerVM = koinViewModel(viewModelStoreOwner = activity)
    val runningCount = remember(subAgentRuns) {
        subAgentRuns.count { it.status == SubAgentStatus.RUNNING || it.status == SubAgentStatus.PENDING }
    }
    val doneCount = remember(subAgentRuns) {
        subAgentRuns.size - runningCount
    }

    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        navigationIcon = {
            if (!bigScreen) {
                IconButton(
                    onClick = {
                        scope.launch { drawerState.open() }
                    }
                ) {
                    Icon(HugeIcons.Menu03, stringResource(R.string.menu))
                }
            }
        },
        title = {
            val editTitleWarning = stringResource(R.string.chat_page_edit_title_warning)
            Surface(
                onClick = {
                    if (conversation.messageNodes.isNotEmpty()) {
                        drawerVm.requestRenameConversation(conversation)
                    } else {
                        toaster.show(editTitleWarning, type = ToastType.Warning)
                    }
                },
                color = Color.Transparent,
            ) {
                Column {
                    val assistant = settings.getAssistantById(conversation.assistantId) ?: settings.getCurrentAssistant()
                    val model = conversation.chatModelId?.let { settings.findModelById(it) }
                        ?: settings.getChatModelOf(conversation)
                        ?: settings.getCurrentChatModel()
                    val provider = model?.findProvider(providers = settings.providers, checkOverwrite = false)
                    Text(
                        text = conversation.title.ifBlank { stringResource(R.string.chat_page_new_chat) },
                        maxLines = 1,
                        style = MaterialTheme.typography.bodyMedium,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (model != null && provider != null) {
                        val isSubAgentConv = conversation.title.startsWith("[Sub-agent")
                        val subAgentName = if (isSubAgentConv) {
                            if (conversation.title.startsWith("[Sub-agent: ")) {
                                conversation.title.substringAfter("[Sub-agent: ", "").substringBefore("]").trim().takeIf { it.isNotBlank() }
                            } else {
                                val reg = org.koin.java.KoinJavaComponent.getKoin().getOrNull<me.rerere.rikkahub.subagent.SubAgentRegistry>()
                                reg?.getByConversationId(conversation.id.toString())?.agentName
                                    ?: settings.subAgents.firstOrNull { it.enabled }?.name
                            }
                        } else null
                        val headerAssistantLabel = if (isSubAgentConv && subAgentName != null) {
                            "Sub-agent: $subAgentName"
                        } else if (isSubAgentConv) {
                            "Sub-agent"
                        } else {
                            assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
                        }
                        Text(
                            text = "$headerAssistantLabel / ${model.displayName} (${provider.name})",
                            overflow = TextOverflow.Ellipsis,
                            maxLines = 1,
                            color = LocalContentColor.current.copy(0.65f),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 8.sp,
                            )
                        )
                    }
                }
            }
        },
        actions = {
            Surface(
                onClick = onClickInspector,
                shape = RoundedCornerShape(16.dp),
                color = if (runningCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                modifier = Modifier.padding(end = 4.dp),
            ) {
                Text(
                    text = when {
                        runningCount > 0 -> "🤖 $runningCount · $doneCount ▼"
                        subAgentRuns.isNotEmpty() -> "🤖 ${subAgentRuns.size} ▼"
                        else -> "🧠"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (runningCount > 0) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }

            IconButton(
                onClick = {
                    onClickMenu()
                }
            ) {
                Icon(if (previewMode) HugeIcons.Cancel01 else HugeIcons.LeftToRightListBullet, stringResource(R.string.accessibility_chat_options))
            }

            IconButton(
                onClick = {
                    onNewChat()
                }
            ) {
                Icon(HugeIcons.MessageAdd01, stringResource(R.string.chat_page_new_message))
            }
        },
    )
}

@Composable
private fun ChatHarnessInspectorSheet(
    conversation: Conversation,
    assistant: Assistant,
    chatModel: Model?,
    setting: Settings,
    subAgentRuns: List<SubAgentRun>,
    onCancelSubAgent: (String) -> Unit,
    onCompactContext: () -> Unit,
    onOpenHarnessSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    var selectedTab by remember {
        mutableIntStateOf(if (subAgentRuns.any { it.status == SubAgentStatus.RUNNING }) 1 else 0)
    }

    val provider = remember(chatModel, setting.providers) {
        chatModel?.findProvider(setting.providers, checkOverwrite = false)
    }
    val effectiveContextLimit = remember(chatModel, provider, setting.enableUpstreamContextDiscovery) {
        if (chatModel != null) {
            if (setting.enableUpstreamContextDiscovery) {
                UpstreamContextRegistry.resolveContextLength(chatModel, provider?.id?.toString())
            } else {
                chatModel.contextLength?.takeIf { it > 0 }
            }
        } else null
    }
    val discoveredContextLimit = remember(chatModel, provider, setting.enableUpstreamContextDiscovery) {
        if (chatModel != null && setting.enableUpstreamContextDiscovery) {
            UpstreamContextRegistry.getDiscoveredContextLength(chatModel.modelId, provider?.id?.toString())
        } else null
    }
    val historyTokensEstimate = remember(conversation.messageNodes) {
        ContextBudgetPlanner.estimateInputTokens(conversation.currentMessages)
    }

    ModalBottomSheet(
        sheetState = sheetState,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilterChip(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("🧠 Context & Memory") },
                )
                FilterChip(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("🤖 Sub-Agents (${subAgentRuns.size})") },
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = onOpenHarnessSettings,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Settings03,
                        contentDescription = "Harness Settings",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (selectedTab == 0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "Context Budget & Model Telemetry",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Model: ${chatModel?.displayName ?: "None"} (${provider?.name ?: "-"})",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Context Ceiling: ${effectiveContextLimit?.let { "${it / 1000}k ($it tok)" } ?: "Unknown"}" +
                                (if (discoveredContextLimit != null) " [Auto-discovered]" else ""),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            text = "Active Context Estimate: ~${historyTokensEstimate} tokens (${conversation.messageNodes.size} total turns)",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        val effectiveCap = assistant.maxTools ?: setting.maxToolsSoftCap
                        Text(
                            text = if (effectiveCap <= 0) {
                                "Tool Soft Cap: Unlimited"
                            } else {
                                "Tool Soft Cap: $effectiveCap tools/turn"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                        if (!conversation.workspaceCwd.isNullOrBlank()) {
                            Text(
                                text = "Workspace CWD: ${conversation.workspaceCwd}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        FilledTonalButton(
                            onClick = onCompactContext,
                            enabled = conversation.messageNodes.size >= 2,
                        ) {
                            Text("⚡ Compact Conversation History Now")
                        }
                    }
                }
            } else {
                if (subAgentRuns.isEmpty()) {
                    Text(
                        text = "No sub-agents have been dispatched in this session yet.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    subAgentRuns.forEach { run ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val itemLabel = if (run.agentName != null && !run.label.contains(run.agentName, ignoreCase = true)) {
                                        "[${run.agentName}] ${run.label}"
                                    } else {
                                        run.label.ifBlank { run.agentName ?: run.id }
                                    }
                                    Text(
                                        text = itemLabel,
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = run.status.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = when (run.status) {
                                            SubAgentStatus.RUNNING, SubAgentStatus.PENDING -> MaterialTheme.colorScheme.primary
                                            SubAgentStatus.SUCCEEDED -> MaterialTheme.colorScheme.tertiary
                                            else -> MaterialTheme.colorScheme.error
                                        },
                                    )
                                }
                                Text(
                                    text = "Model: ${run.resolvedModelSlug ?: run.attemptedModel ?: "inherited"} (${run.providerName ?: "default"})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = "Tokens: ${run.tokensIn + run.tokensOut} (in=${run.tokensIn}, out=${run.tokensOut}) · Steps: ${run.tripCount}/${run.maxTrips}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = run.task,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!run.error.isNullOrBlank()) {
                                    Text(
                                        text = "Error: ${run.error}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                if (run.status == SubAgentStatus.RUNNING || run.status == SubAgentStatus.PENDING) {
                                    OutlinedButton(
                                        onClick = { onCancelSubAgent(run.id) },
                                    ) {
                                        Text("Cancel Sub-Agent")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
