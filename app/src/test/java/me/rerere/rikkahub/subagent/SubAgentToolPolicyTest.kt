package me.rerere.rikkahub.subagent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

@OptIn(ExperimentalUuidApi::class)
class SubAgentToolPolicyTest {

    @Test
    fun `default catalog permits workspace tools and explicit role tools only`() {
        val build = buildSubAgentToolPolicy(
            roleTools = listOf("custom_lookup"),
            capabilities = emptyList(),
        )
        assertTrue("policy build must succeed", build is SubAgentPolicyBuild.Ok)
        val policy = (build as SubAgentPolicyBuild.Ok).policy

        // Workspace tools & read-only file inspection tools always permitted
        assertTrue(policy.allows("workspace_read_file"))
        assertTrue(policy.allows("workspace_write_file"))
        assertTrue(policy.allows("workspace_shell"))
        assertTrue(policy.allows("read"))
        assertTrue(policy.allows("read_file"))
        assertTrue(policy.allows("list_files"))
        assertTrue(policy.allows("find_files"))
        assertTrue(policy.allows("file_info"))
        assertTrue(policy.allows("inspect_file"))
        assertTrue(policy.allows("verify_ledger"))

        // Explicit role tools permitted
        assertTrue(policy.allows("custom_lookup"))

        // Assistant surface tools denied by default
        assertFalse("memory_tool must be denied by default", policy.allows("memory_tool"))
        assertFalse("shizuku_exec must be denied by default", policy.allows("shizuku_exec"))
        assertFalse("termux_run_command must be denied by default", policy.allows("termux_run_command"))
        assertFalse("ssh_exec must be denied by default", policy.allows("ssh_exec"))
        assertFalse("keystore_sign must be denied by default", policy.allows("keystore_sign"))
        assertFalse("schedule_job must be denied by default", policy.allows("schedule_job"))
        assertFalse("workflow_run must be denied by default", policy.allows("workflow_run"))
        assertFalse("subagent_dispatch must be denied by default", policy.allows("subagent_dispatch"))
        assertFalse("send_sms must be denied by default", policy.allows("send_sms"))
    }

    @Test
    fun `opt-in capabilities grant their respective tools`() {
        val build = buildSubAgentToolPolicy(
            roleTools = emptyList(),
            capabilities = listOf("memory", "ssh", "keystore"),
        )
        assertTrue(build is SubAgentPolicyBuild.Ok)
        val policy = (build as SubAgentPolicyBuild.Ok).policy

        // Granted (memory is read-only for sub-agents)
        assertTrue(policy.allows("memory_tool"))
        assertTrue(policy.allows("memory_read"))
        assertTrue(policy.allows("memory_list"))
        assertFalse("memory_write must never be allowed for sub-agents", policy.allows("memory_write"))
        assertFalse("memory_str_replace must never be allowed for sub-agents", policy.allows("memory_str_replace"))
        assertFalse("memory_append must never be allowed for sub-agents", policy.allows("memory_append"))
        assertFalse("memory_delete must never be allowed for sub-agents", policy.allows("memory_delete"))
        assertFalse("save_memory must never be allowed for sub-agents", policy.allows("save_memory"))
        assertTrue(policy.allows("ssh_exec"))
        assertTrue(policy.allows("ssh_upload"))
        assertTrue(policy.allows("keystore_generate_key"))
        assertTrue(policy.allows("keystore_sign"))

        // Not granted
        assertFalse(policy.allows("schedule_job"))
        assertFalse(policy.allows("workflow_run"))
        assertFalse(policy.allows("shizuku_exec"))
        assertFalse(policy.allows("subagent_dispatch"))
    }

    @Test
    fun `unknown capabilities fail policy build`() {
        val build = buildSubAgentToolPolicy(
            roleTools = emptyList(),
            capabilities = listOf("memory", "invalid_cap_name"),
        )
        assertTrue("unknown capability must fail the build", build is SubAgentPolicyBuild.UnknownCapability)
        val unknown = (build as SubAgentPolicyBuild.UnknownCapability).names
        assertEquals(listOf("invalid_cap_name"), unknown)
    }

    @Test
    fun `SubAgentToolPolicies tracks subagent conversations and cleans up`() {
        val convId = Uuid.random()
        val build = buildSubAgentToolPolicy(
            roleTools = listOf("role_tool_x"),
            capabilities = emptyList(),
        )
        val policy = (build as SubAgentPolicyBuild.Ok).policy

        assertFalse(SubAgentToolPolicies.isSubAgent(convId))
        assertTrue("unregistered conversation permits everything by default", SubAgentToolPolicies.permits(convId, "shizuku_exec"))

        SubAgentToolPolicies.register(convId, policy)
        assertTrue(SubAgentToolPolicies.isSubAgent(convId))
        assertTrue(SubAgentToolPolicies.permits(convId, "workspace_shell"))
        assertTrue(SubAgentToolPolicies.permits(convId, "role_tool_x"))
        assertFalse("shizuku_exec must be blocked under subagent policy", SubAgentToolPolicies.permits(convId, "shizuku_exec"))

        SubAgentToolPolicies.unregister(convId)
        assertFalse(SubAgentToolPolicies.isSubAgent(convId))
    }

    @Test
    fun `browser search and subagent capabilities grant comprehensive toolsets`() {
        val build = buildSubAgentToolPolicy(
            roleTools = emptyList(),
            capabilities = listOf("browser", "search", "subagent", "schedule"),
        )
        assertTrue(build is SubAgentPolicyBuild.Ok)
        val policy = (build as SubAgentPolicyBuild.Ok).policy

        // Browser tools
        assertTrue(policy.allows("browser_open"))
        assertTrue(policy.allows("browser_click"))
        assertTrue(policy.allows("browser_type"))
        assertTrue(policy.allows("browser_screenshot"))
        assertTrue(policy.allows("browser_eval_js"))
        assertTrue(policy.allows("browser_scroll"))

        // Search tools
        assertTrue(policy.allows("search_web"))
        assertTrue(policy.allows("scrape_web"))
        assertTrue(policy.allows("web_fetch"))
        assertTrue(policy.allows("web_extract"))

        // SubAgent orchestration tools remain unconditionally denied even if requested
        assertFalse(policy.allows("subagent_dispatch"))
        assertFalse(policy.allows("subagent_list"))
        assertFalse(policy.allows("subagent_get"))
        assertFalse(policy.allows("subagent_cancel"))
        assertFalse(policy.allows("subagent_reinject"))

        // Schedule & workflow tools
        assertTrue(policy.allows("schedule_job"))
        assertTrue(policy.allows("workflow_create"))
        assertTrue(policy.allows("workflow_run"))

        // Denied tools (keystore, ssh, android not in granted list)
        assertFalse(policy.allows("keystore_sign"))
        assertFalse(policy.allows("ssh_exec"))
        assertFalse(policy.allows("tap"))
    }

    @Test
    fun `explicit roleTools cannot bypass forbidden subagent orchestration or memory write blocks`() {
        val build = buildSubAgentToolPolicy(
            roleTools = listOf("subagent_dispatch", "subagent_reinject", "memory_write", "save_memory"),
            capabilities = listOf("subagent", "memory"),
        )
        assertTrue(build is SubAgentPolicyBuild.Ok)
        val policy = (build as SubAgentPolicyBuild.Ok).policy

        assertFalse(policy.allows("subagent_dispatch"))
        assertFalse(policy.allows("subagent_reinject"))
        assertFalse(policy.allows("memory_write"))
        assertFalse(policy.allows("memory_str_replace"))
        assertFalse(policy.allows("memory_append"))
        assertFalse(policy.allows("memory_delete"))
        assertFalse(policy.allows("save_memory"))
    }
}