package me.rerere.rikkahub.data.ai.prompts

internal val DEFAULT_COMPRESS_PROMPT = """
    You are a conversation compression assistant creating a continuation handoff so an AI assistant can seamlessly resume the exact active task without asking the user to re-explain anything.

    Requirements:
    1. Structure the summary clearly with:
       - **Current Goal & Active Task**: exact user request, requirements, and constraints
       - **Completed Work & Current State**: concrete progress, files read/created/modified (exact paths), symbols, commands run, verified facts, and any unresolved errors
       - **Exact Next Steps**: what remains to be done right now so work can continue immediately
       - **Completed Tool Calls & Outcomes**: tool names, key arguments, and factual results/errors
    2. Keep technical identifiers, file paths, URLs, IDs, code symbols, and user preferences verbatim
    3. Keep the summary in the same language as the original conversation (using {locale} where prose is needed)
    4. Target approximately {target_tokens} tokens
    5. Output the summary directly without any explanations or meta-commentary
    6. Start the output with a clear indicator that this is a summary (e.g., "[Summary of previous conversation]" or equivalent in the target language)

    {additional_context}

    <conversation>
    {content}
    </conversation>
""".trimIndent()
