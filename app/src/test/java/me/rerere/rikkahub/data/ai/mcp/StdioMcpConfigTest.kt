package me.rerere.rikkahub.data.ai.mcp

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import me.rerere.rikkahub.data.repository.splitCommandTokens
import me.rerere.rikkahub.data.repository.tokenizeStdioCommand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StdioMcpConfigTest {

    @Test
    fun `stdio server config round trips through kotlinx serialization`() {
        val original: McpServerConfig = McpServerConfig.StdioTransportServer(
            commonOptions = McpCommonOptions(name = "repomix"),
            command = "/usr/bin/repomix",
            args = listOf("--mcp"),
            env = listOf("NODE_ENV" to "production"),
            workspaceId = "ws-123",
            cwd = "repo",
        )

        val encoded = Json.encodeToString(original)
        val decoded = Json.decodeFromString<McpServerConfig>(encoded)

        assertTrue(decoded is McpServerConfig.StdioTransportServer)
        val stdio = decoded as McpServerConfig.StdioTransportServer
        assertEquals("repomix", stdio.commonOptions.name)
        assertEquals("/usr/bin/repomix", stdio.command)
        assertEquals(listOf("--mcp"), stdio.args)
        assertEquals(listOf("NODE_ENV" to "production"), stdio.env)
        assertEquals("ws-123", stdio.workspaceId)
        assertEquals("repo", stdio.cwd)
        assertEquals("stdio:///usr/bin/repomix --mcp", stdio.serverUrl)
    }

    @Test
    fun `stdio connection key reacts to command args and workspace changes`() {
        val base = McpServerConfig.StdioTransportServer(
            commonOptions = McpCommonOptions(name = "repomix"),
            command = "repomix",
            args = listOf("--mcp"),
        )

        assertNotEquals(base.connectionKey(), base.copy(args = listOf("--mcp", "--verbose")).connectionKey())
        assertNotEquals(base.connectionKey(), base.copy(workspaceId = "ws-2").connectionKey())
        assertNotEquals(base.connectionKey(), base.copy(env = listOf("DEBUG" to "1")).connectionKey())
    }

    @Test
    fun `tokenizeStdioCommand splits command strings and honors explicit args`() {
        assertEquals(
            listOf("repomix", "--mcp"),
            tokenizeStdioCommand("repomix --mcp", emptyList()),
        )
        assertEquals(
            listOf("/usr/bin/repomix", "--mcp", "--include", "src/**/*.kt"),
            tokenizeStdioCommand("/usr/bin/repomix", listOf("--mcp", "--include", "src/**/*.kt")),
        )
        assertEquals(
            listOf("npx", "-y", "@modelcontextprotocol/server-filesystem", "/workspace/my dir"),
            splitCommandTokens("npx -y @modelcontextprotocol/server-filesystem \"/workspace/my dir\""),
        )
    }
}
