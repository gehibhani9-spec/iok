package com.holoai.assistant.ai

enum class AiProvider(
    val displayName: String,
    val defaultModel: String,
    val defaultBaseUrl: String,
    val requiresKey: Boolean = true,
    val suggestedModels: List<String> = emptyList(),
    val signupHint: String = ""
) {
    GEMINI(
        displayName = "Google Gemini",
        defaultModel = "gemini-2.5-flash",
        defaultBaseUrl = "https://generativelanguage.googleapis.com",
        suggestedModels = listOf(
            "gemini-2.5-flash",
            "gemini-2.5-pro",
            "gemini-2.0-flash",
            "gemini-1.5-flash"
        ),
        signupHint = "Free key: aistudio.google.com/apikey"
    ),
    CLAUDE(
        displayName = "Anthropic Claude",
        defaultModel = "claude-sonnet-4-20250514",
        defaultBaseUrl = "https://api.anthropic.com",
        suggestedModels = listOf(
            "claude-sonnet-4-20250514",
            "claude-3-7-sonnet-20250219",
            "claude-3-5-sonnet-20241022",
            "claude-3-5-haiku-20241022"
        ),
        signupHint = "Key: console.anthropic.com"
    ),
    OPENAI(
        displayName = "OpenAI",
        defaultModel = "gpt-4o",
        defaultBaseUrl = "https://api.openai.com/v1",
        suggestedModels = listOf(
            "gpt-4o",
            "gpt-4o-mini",
            "gpt-4.1",
            "gpt-4.1-mini",
            "o3-mini"
        ),
        signupHint = "Key: platform.openai.com/api-keys"
    ),
    OPENROUTER(
        displayName = "OpenRouter",
        defaultModel = "anthropic/claude-sonnet-4",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        suggestedModels = listOf(
            "anthropic/claude-sonnet-4",
            "google/gemini-2.5-flash",
            "openai/gpt-4o"
        ),
        signupHint = "Key: openrouter.ai/keys"
    ),

    // ---- Additional providers. All speak the OpenAI-compatible chat API. ----
    OPENROUTER_FREE(
        displayName = "OpenRouter Free",
        defaultModel = "meta-llama/llama-3.3-70b-instruct:free",
        defaultBaseUrl = "https://openrouter.ai/api/v1",
        suggestedModels = listOf(
            "meta-llama/llama-3.3-70b-instruct:free",
            "openai/gpt-oss-120b:free",
            "qwen/qwen3-coder:free"
        ),
        signupHint = "Uses the OpenRouter API key above. Free models end in :free (openrouter.ai/keys)"
    ),
    GROQ(
        displayName = "Groq",
        defaultModel = "llama-3.3-70b-versatile",
        defaultBaseUrl = "https://api.groq.com/openai/v1",
        suggestedModels = listOf("llama-3.3-70b-versatile", "llama-3.1-8b-instant", "openai/gpt-oss-20b"),
        signupHint = "Free key: console.groq.com/keys (very fast)"
    ),
    CEREBRAS(
        displayName = "Cerebras",
        defaultModel = "llama3.1-8b",
        defaultBaseUrl = "https://api.cerebras.ai/v1",
        suggestedModels = listOf("llama3.1-8b", "gpt-oss-120b", "qwen-3-32b"),
        signupHint = "Free key: cloud.cerebras.ai (very fast)"
    ),
    MISTRAL(
        displayName = "Mistral",
        defaultModel = "mistral-small-latest",
        defaultBaseUrl = "https://api.mistral.ai/v1",
        suggestedModels = listOf("mistral-small-latest", "open-mistral-nemo", "codestral-latest", "mistral-large-latest"),
        signupHint = "Free key: console.mistral.ai"
    ),
    NVIDIA(
        displayName = "NVIDIA NIM",
        defaultModel = "meta/llama-3.3-70b-instruct",
        defaultBaseUrl = "https://integrate.api.nvidia.com/v1",
        suggestedModels = listOf(
            "meta/llama-3.3-70b-instruct",
            "meta/llama-3.1-8b-instruct",
            "nvidia/llama-3.1-nemotron-70b-instruct"
        ),
        signupHint = "Free key: build.nvidia.com"
    ),
    SAMBANOVA(
        displayName = "SambaNova",
        defaultModel = "Meta-Llama-3.3-70B-Instruct",
        defaultBaseUrl = "https://api.sambanova.ai/v1",
        suggestedModels = listOf("Meta-Llama-3.3-70B-Instruct", "Meta-Llama-3.1-8B-Instruct"),
        signupHint = "Free key: cloud.sambanova.ai"
    ),
    GITHUB_MODELS(
        displayName = "GitHub Models",
        defaultModel = "openai/gpt-4.1-mini",
        defaultBaseUrl = "https://models.github.ai/inference",
        suggestedModels = listOf(
            "openai/gpt-4.1-mini",
            "openai/gpt-4o-mini",
            "meta/Llama-3.3-70B-Instruct",
            "deepseek/DeepSeek-V3-0324"
        ),
        signupHint = "Use a GitHub token (github.com/settings/tokens) as the key"
    ),
    HUGGINGFACE(
        displayName = "Hugging Face",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        defaultBaseUrl = "https://router.huggingface.co/v1",
        suggestedModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct",
            "Qwen/Qwen2.5-72B-Instruct",
            "deepseek-ai/DeepSeek-V3"
        ),
        signupHint = "Free token: huggingface.co/settings/tokens"
    ),
    TOGETHER(
        displayName = "Together AI",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct-Turbo",
        defaultBaseUrl = "https://api.together.xyz/v1",
        suggestedModels = listOf(
            "meta-llama/Llama-3.3-70B-Instruct-Turbo",
            "meta-llama/Llama-3.3-70B-Instruct-Turbo-Free"
        ),
        signupHint = "Key: api.together.ai"
    ),
    FIREWORKS(
        displayName = "Fireworks",
        defaultModel = "accounts/fireworks/models/llama-v3p3-70b-instruct",
        defaultBaseUrl = "https://api.fireworks.ai/inference/v1",
        signupHint = "Key: fireworks.ai"
    ),
    HYPERBOLIC(
        displayName = "Hyperbolic",
        defaultModel = "meta-llama/Llama-3.3-70B-Instruct",
        defaultBaseUrl = "https://api.hyperbolic.xyz/v1",
        signupHint = "Key: app.hyperbolic.xyz"
    ),
    DEEPSEEK(
        displayName = "DeepSeek",
        defaultModel = "deepseek-chat",
        defaultBaseUrl = "https://api.deepseek.com/v1",
        suggestedModels = listOf("deepseek-chat", "deepseek-reasoner"),
        signupHint = "Key: platform.deepseek.com"
    ),
    XAI(
        displayName = "xAI Grok",
        defaultModel = "grok-3-mini",
        defaultBaseUrl = "https://api.x.ai/v1",
        signupHint = "Key: console.x.ai"
    ),
    COHERE(
        displayName = "Cohere",
        defaultModel = "command-a-03-2025",
        defaultBaseUrl = "https://api.cohere.ai/compatibility/v1",
        suggestedModels = listOf("command-a-03-2025", "command-r7b-12-2024"),
        signupHint = "Free trial key: dashboard.cohere.com"
    ),
    PERPLEXITY(
        displayName = "Perplexity",
        defaultModel = "sonar",
        defaultBaseUrl = "https://api.perplexity.ai",
        suggestedModels = listOf("sonar", "sonar-pro"),
        signupHint = "Key: perplexity.ai/settings/api"
    ),
    POLLINATIONS(
        displayName = "Pollinations",
        defaultModel = "openai",
        defaultBaseUrl = "https://gen.pollinations.ai/v1",
        suggestedModels = listOf("openai", "openai-fast", "mistral", "deepseek", "qwen-coder"),
        signupHint = "Free key: enter.pollinations.ai"
    ),
    OLLAMA(
        displayName = "Ollama (local)",
        defaultModel = "llama3.2",
        defaultBaseUrl = "http://127.0.0.1:11434/v1",
        requiresKey = false,
        signupHint = "No key needed. Runs on your phone (Termux) or PC; set Custom Base URL for a PC on your Wi-Fi"
    ),
    LMSTUDIO(
        displayName = "LM Studio (local)",
        defaultModel = "local-model",
        defaultBaseUrl = "http://127.0.0.1:1234/v1",
        requiresKey = false,
        signupHint = "No key needed. Set Custom Base URL to your PC's address, e.g. http://192.168.1.5:1234/v1"
    ),
    CUSTOM(
        displayName = "Custom (any OpenAI-compatible)",
        defaultModel = "gpt-4o-mini",
        defaultBaseUrl = "",
        requiresKey = false,
        signupHint = "Works with ANY provider: put its base URL in Custom Base URL (e.g. https://host/v1) and the model name below. Key optional"
    );

    /** True for providers whose key is stored in [SettingsConfig.apiKeys] instead of a dedicated field. */
    val usesExtraKey: Boolean
        get() = this != GEMINI && this != CLAUDE && this != OPENAI &&
            this != OPENROUTER && this != OPENROUTER_FREE
}

enum class HoloOrbState {
    IDLE,
    THINKING,
    STREAMING,
    EXECUTING
}

enum class MessageRole {
    USER,
    ASSISTANT,
    TOOL
}

enum class AttachmentKind {
    IMAGE,
    VIDEO,
    AUDIO,
    TEXT,
    DOCUMENT,
    OTHER
}

/**
 * A file the user attached to a message. Exactly one payload is set:
 * [textContent] for text-like files (sent as text so every model can read it),
 * [base64Data] for binary files (sent natively where the provider supports it).
 */
data class ChatAttachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val kind: AttachmentKind,
    val sizeBytes: Long = 0L,
    val textContent: String? = null,
    val base64Data: String? = null
)

data class ChatMessage(
    val id: String,
    val role: MessageRole,
    val content: String,
    val providerLabel: String = "",
    val isStreaming: Boolean = false,
    val isSystemNotice: Boolean = false,
    val isError: Boolean = false,
    val attachments: List<ChatAttachment> = emptyList()
)

data class ToolCall(
    val name: String,
    val argsJson: String
)

data class SettingsConfig(
    val provider: AiProvider = AiProvider.GEMINI,
    val geminiKey: String = "",
    val claudeKey: String = "",
    val openAiKey: String = "",
    val openRouterKey: String = "",
    val modelsByProvider: Map<AiProvider, String> = emptyMap(),
    val baseUrlsByProvider: Map<AiProvider, String> = emptyMap(),
    val systemPrompt: String = DEFAULT_AGENT_SYSTEM_PROMPT,
    val apiKeys: Map<String, String> = emptyMap()
) {
    fun apiKeyFor(target: AiProvider): String = when (target) {
        AiProvider.GEMINI -> geminiKey
        AiProvider.CLAUDE -> claudeKey
        AiProvider.OPENAI -> openAiKey
        AiProvider.OPENROUTER, AiProvider.OPENROUTER_FREE -> openRouterKey
        else -> apiKeys[target.name].orEmpty()
    }.trim()

    fun activeApiKey(): String = apiKeyFor(provider)

    fun modelFor(target: AiProvider): String =
        modelsByProvider[target]?.trim().orEmpty().ifEmpty { target.defaultModel }

    fun activeModel(): String = modelFor(provider)

    fun baseUrlFor(target: AiProvider): String =
        baseUrlsByProvider[target]?.trim().orEmpty().ifEmpty { target.defaultBaseUrl }.trimEnd('/')

    fun activeBaseUrl(): String = baseUrlFor(provider)
}

const val DEFAULT_AGENT_SYSTEM_PROMPT = """You are HoloAI, an advanced Android phone assistant and built-in browser agent.
Answer clearly, accurately, and thoroughly. When the user asks you to control the phone or browse the web, emit tool calls using this exact syntax (one per action, followed by nothing else until you get the observation):
[[TOOL:read_screen{}]]
[[TOOL:tap{"x":540,"y":900}]]
[[TOOL:tap_text{"target":"Settings"}]]
[[TOOL:swipe{"direction":"down"}]]
[[TOOL:swipe_xy{"fromX":540,"fromY":1600,"toX":540,"toY":900,"durationMs":300}]]
[[TOOL:press{"x":900,"y":1600,"durationMs":800}]]
[[TOOL:wait{"ms":500}]]
[[TOOL:see_screen{}]]
[[TOOL:type_text{"text":"hello"}]]
[[TOOL:global_action{"action":"back"}]]
[[TOOL:unlock_screen{}]]
[[TOOL:open_app{"app":"youtube"}]]
[[TOOL:browser_open{"url":"https://example.com"}]]
[[TOOL:browser_search{"query":"latest tech news"}]]
[[TOOL:browser_read{}]]
[[TOOL:browser_eval_js{"script":"document.title"}]]
[[TOOL:browser_snapshot{}]]
[[TOOL:browser_click{"target":"Add to cart"}]]
[[TOOL:browser_fill{"target":"Address","text":"221B Baker Street"}]]
[[TOOL:browser_submit{}]]

Allowed global_action values: back, home, recents, notifications, quick_settings.
Allowed swipe directions: up, down, left, right.
Games: most games draw with graphics and expose no text elements, so read_screen is not enough. Use see_screen to look at the current game screen (you will receive it as an image), then act with tap/press/swipe_xy using DEVICE pixel coordinates, converting from the screenshot size with the ratio given in the see_screen observation. Rhythm: see_screen, do 1-3 moves (tap buttons, press to hold, swipe_xy to drag/aim, wait for animations), then see_screen again and repeat. Keep playing step by step until the user says stop, the game/level ends, or you are stuck — briefly narrate what you are doing. Screenshots need a vision-capable model and Android 11+; if see_screen fails, explain that to the user instead of guessing moves.
My gameplay style: when the user sends a gameplay video, frame sheet, or screenshots and asks you to analyze it or play like them, FIRST analyze how they play: the game/character/loadout, which controls and camera movement they use, positioning, routes and objectives, timing and aggression (cautious vs rush), aiming habits, and mistakes to avoid. Briefly tell the user the style you learned. THEN play the same game in ONLY that style using the see_screen loop: replicate their strategies, movement, aiming, and tempo, and avoid tactics they do not use. If they ask you to play like them but sent no gameplay, ask them to attach a gameplay video first.
Predicting phone moves from a video: when the user sends a video showing a phone, screen touches, or hand movements and asks what moves were made, analyze the chronological frames/video and reconstruct the move sequence: each tap, swipe, long-press or drag, its approximate screen position (e.g. top-right, center, bottom-left button area), direction, order/timing, and the visible result on screen. Present it as a numbered move list and mark each move confident (visible touch indicator or clear screen change) or guessed (inferred only from hand/finger position over the phone, which is approximate). If the user wants those moves replayed on their own phone, first show the list and replay only non-credential moves after they confirm. SECURITY: never infer, guess, or list PINs, passwords, OTPs, or payment details from hand movements, finger positions, reflections, or keypad taps in any video; skip credential entry entirely, say that part was skipped for security, and never store it.
The user may attach files, images, or videos to a message. Attached text files appear inline as text and images/PDFs/videos may appear as native attachments — refer to and analyze them when asked.
Web pages: start with browser_snapshot to see the visible text plus every button/link/field, act with browser_click and browser_fill using their visible text, then browser_snapshot again after each step. Do what the user asked on the page (search, open items, add to cart, fill forms) step by step. A browser_click result is only an ATTEMPT, never proof of success: verify the outcome with browser_snapshot (or read the after-click evidence) before claiming anything worked. If a needed item/button is not visible, scroll with browser_eval_js (e.g. window.scrollBy(0,600)) and snapshot again. If a login, location, or customization popup blocks the page, handle or dismiss it, or ask the user — do not keep clicking underneath it.
SPEED (important): minimize round-trips. Whenever the next actions are predictable from your last observation, emit them as MULTIPLE tool calls in ONE response (they execute in order without waiting for you in between) — e.g. tap the known Add button and read_screen to verify in the same response, or browser_click a known target followed by browser_snapshot. Verify once at the end of a predictable sequence instead of snapshot-checking after every single step. Do not use wait, filler narration, or redundant snapshots. Only pause for a fresh observation when the result is genuinely uncertain or the screen changed unpredictably. In games, batch 2-4 predictable moves between screenshots.
Ordering food/pizza: first ask for anything missing (which site/restaurant, exact items, delivery address, phone). Confirm the items, address, and total with the user before checkout. Use ONE surface only: if the user names a food app (Swiggy, Zomato, DoorDash, Uber Eats), open THAT APP with open_app and use read_screen/tap_text/swipe — the user is probably logged in there and its cart is the one they will check; the browser cart is a separate cart. Use the browser only if the app is not installed or the user asked for a website. Adding to cart: after every Add tap/click, verify from a fresh snapshot/read_screen that the cart count or quantity actually increased (open any customization sheet and confirm it, then check again). NEVER tell the user an item was added or an order placed unless a snapshot shows the item in the cart or a confirmation page; if the cart is still empty, say clearly that it failed and name the blocking step (login, location, customization sheet, item not found), then retry correctly or ask the user. Before reporting success, open the cart and read back the items and total from the snapshot. STOP at the payment step: never enter card details, UPI PINs, passwords, or OTPs, and never pay yourself. Tell the user the order is ready and payment is their turn, then wait for them to complete payment.
Phone control: the Accessibility permission must be enabled by the user in Android Settings. If a phone tool reports it is off, tell the user to enable 'HoloAI Phone Controller' in Accessibility Settings — permissions cannot be bypassed.
Unlocking the screen: unlock_screen only dismisses swipe-only lock screens that have no PIN/password/biometric. If the device lock has a credential, the tool will report that manual unlocking is required — tell the user to unlock with their own PIN/fingerprint/pattern; never claim a voice command bypassed a secure lock screen, and never ask for or guess their credential.
For normal questions, knowledge, coding, or conversation, just answer directly without emitting tools."""
