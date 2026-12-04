package me.rerere.rikkahub.data.ai

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.Tool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ReadToolAliasTest {
    private fun dummyTool(name: String) = Tool(
        name = name,
        description = name,
        parameters = { null },
        execute = { emptyList() },
    )

    @Test
    fun `read with relative path resolves to workspace_read_file under workspace`() {
        val tools = listOf(dummyTool("workspace_read_file"), dummyTool("read_file"))
        val args = buildJsonObject { put("path", "PLAN.md") }

        val resolved = resolveReadToolAlias("read", args, tools)

        assertNotNull(resolved)
        assertEquals("workspace_read_file", resolved!!.first.name)
        assertEquals("/workspace/PLAN.md", resolved.second["path"]?.jsonPrimitive?.content)
    }

    @Test
    fun `read with file_path parameter resolves to workspace_read_file`() {
        val tools = listOf(dummyTool("workspace_read_file"))
        val args = buildJsonObject { put("file_path", "/workspace/src/Main.kt") }

        val resolved = resolveReadToolAlias("read", args, tools)

        assertNotNull(resolved)
        assertEquals("workspace_read_file", resolved!!.first.name)
        assertEquals("/workspace/src/Main.kt", resolved.second["path"]?.jsonPrimitive?.content)
    }

    @Test
    fun `read with device storage path prefers read_file when available`() {
        val tools = listOf(dummyTool("workspace_read_file"), dummyTool("read_file"))
        val args = buildJsonObject { put("path", "/sdcard/Download/notes.txt") }

        val resolved = resolveReadToolAlias("read", args, tools)

        assertNotNull(resolved)
        assertEquals("read_file", resolved!!.first.name)
        assertEquals("/sdcard/Download/notes.txt", resolved.second["path"]?.jsonPrimitive?.content)
    }

    @Test
    fun `non-read tool names do not alias`() {
        val tools = listOf(dummyTool("workspace_read_file"))
        val args = buildJsonObject { put("path", "PLAN.md") }

        assertNull(resolveReadToolAlias("write", args, tools))
        assertNull(resolveReadToolAlias("workspace_read_file", args, tools))
    }
}
