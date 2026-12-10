package com.owlex.ai.mcp

/**
 * Connectors a user can add with one tap. Remote ones are reached over HTTP (MCP
 * "Streamable HTTP"); local ones are programs that run inside the chat's or project's own
 * Linux and talk over stdin/stdout. Each has the service's own logo ([brand], see Brands).
 */
object McpCatalog {

    enum class Runtime(val label: String) { Node("Node.js"), Uv("Python (uv)") }

    /**
     * Something the user types when adding a connector: a key that goes in an HTTP header
     * ([header] with [prefix]) or in an environment variable of a local program ([env]).
     */
    data class Field(
        val key: String,
        val label: String,
        val hint: String,
        val header: String? = null,
        val prefix: String = "",
        val env: String? = null,
        val required: Boolean = true,
        /** Where to get it. */
        val getAt: String? = null
    )

    data class Entry(
        val id: String,
        val name: String,
        val brand: String,
        val description: String,
        val url: String? = null,
        val command: String? = null,
        val runtime: Runtime? = null,
        val fields: List<Field> = emptyList()
    ) {
        val local: Boolean get() = command != null
    }

    private fun bearer(label: String, hint: String, getAt: String, required: Boolean = true) =
        Field("token", label, hint, header = "Authorization", prefix = "Bearer ", required = required, getAt = getAt)

    val entries: List<Entry> = listOf(
        Entry(
            "github", "GitHub", "GitHub",
            "Repositories, issues, pull requests, code search and Actions",
            url = "https://api.githubcopilot.com/mcp/",
            fields = listOf(bearer("Personal access token", "github_pat_…", "https://github.com/settings/personal-access-tokens"))
        ),
        Entry(
            "huggingface", "Hugging Face", "HuggingFace",
            "Search models, datasets, Spaces and papers",
            url = "https://huggingface.co/mcp",
            fields = listOf(bearer("Access token (optional)", "hf_…", "https://huggingface.co/settings/tokens", required = false))
        ),
        Entry(
            "cloudflare-docs", "Cloudflare Docs", "Cloudflare",
            "Up-to-date answers from Cloudflare's documentation",
            url = "https://docs.mcp.cloudflare.com/mcp"
        ),
        Entry(
            "stripe", "Stripe", "Stripe",
            "Customers, payments, products, invoices and Stripe's docs",
            url = "https://mcp.stripe.com",
            fields = listOf(bearer("Secret or restricted key", "sk_… or rk_…", "https://dashboard.stripe.com/apikeys"))
        ),
        Entry(
            "supabase", "Supabase", "Supabase",
            "Databases, tables, SQL, edge functions and logs of your projects",
            url = "https://mcp.supabase.com/mcp",
            fields = listOf(bearer("Personal access token", "sbp_…", "https://supabase.com/dashboard/account/tokens"))
        ),
        Entry(
            "linear", "Linear", "Linear",
            "Issues, projects and comments in your Linear workspace",
            url = "https://mcp.linear.app/mcp",
            fields = listOf(bearer("API key", "lin_api_…", "https://linear.app/settings/account/security"))
        ),
        Entry(
            "notion", "Notion", "Notion",
            "Search, read and write pages and databases",
            command = "npx -y @notionhq/notion-mcp-server", runtime = Runtime.Node,
            fields = listOf(Field("token", "Integration secret", "ntn_…", env = "NOTION_TOKEN", getAt = "https://www.notion.so/profile/integrations"))
        ),
        Entry(
            "sentry", "Sentry", "Sentry",
            "Errors, issues and releases of your Sentry projects",
            command = "npx -y @sentry/mcp-server@latest", runtime = Runtime.Node,
            fields = listOf(Field("token", "User auth token", "sntryu_…", env = "SENTRY_ACCESS_TOKEN", getAt = "https://sentry.io/settings/account/api/auth-tokens/"))
        ),
        Entry(
            "brave-search", "Brave Search", "Brave",
            "Search the web, news, images and videos",
            command = "npx -y @brave/brave-search-mcp-server", runtime = Runtime.Node,
            fields = listOf(Field("token", "API key", "BSA…", env = "BRAVE_API_KEY", getAt = "https://api-dashboard.search.brave.com/app/keys"))
        ),
        Entry(
            "duckduckgo", "DuckDuckGo", "DuckDuckGo",
            "Search the web and read pages, free and with no key",
            // With its browser backend: Chrome's TLS fingerprint, or DuckDuckGo blocks the searches.
            command = "uvx --from 'duckduckgo-mcp-server[browser]' duckduckgo-mcp-server", runtime = Runtime.Uv
        ),
        Entry(
            "git", "Git", "Git",
            "Read and change Git repositories in this Linux: status, diff, log, commit",
            command = "uvx mcp-server-git", runtime = Runtime.Uv
        ),
        Entry(
            "filesystem", "Filesystem", "Mcp",
            "Read, write, move and search files in /root of this Linux",
            command = "npx -y @modelcontextprotocol/server-filesystem /root", runtime = Runtime.Node
        ),
        Entry(
            "memory", "Memory", "Mcp",
            "A knowledge graph Owly keeps between conversations",
            command = "npx -y @modelcontextprotocol/server-memory", runtime = Runtime.Node
        ),
        Entry(
            "fetch", "Fetch", "Mcp",
            "Reads web pages as clean text",
            command = "uvx mcp-server-fetch", runtime = Runtime.Uv
        ),
        Entry(
            "time", "Time", "Mcp",
            "Current time and conversions between time zones",
            command = "uvx mcp-server-time", runtime = Runtime.Uv
        ),
        Entry(
            "sequential-thinking", "Sequential Thinking", "Mcp",
            "Step-by-step thinking for hard problems",
            command = "npx -y @modelcontextprotocol/server-sequential-thinking", runtime = Runtime.Node
        )
    )

    fun byId(id: String): Entry? = entries.firstOrNull { it.id == id }

    /** Installs [runtime] in a Linux if it is missing (any of the app's distros). */
    fun setupOf(runtime: Runtime): String = when (runtime) {
        Runtime.Node -> "command -v npx >/dev/null 2>&1 || { " + INSTALL.replace("PKGS", "nodejs npm") + " ; }"
        Runtime.Uv -> "export PATH=/root/.local/bin:\$PATH; command -v uvx >/dev/null 2>&1 || { " +
            "command -v curl >/dev/null 2>&1 || { " + INSTALL.replace("PKGS", "curl ca-certificates") + " ; }; " +
            "curl -LsSf https://astral.sh/uv/install.sh | sh ; }"
    }

    /** Is [runtime] there? Exits 0 when it is. */
    fun checkOf(runtime: Runtime): String = when (runtime) {
        Runtime.Node -> "command -v npx >/dev/null 2>&1"
        Runtime.Uv -> "export PATH=/root/.local/bin:\$PATH; command -v uvx >/dev/null 2>&1"
    }

    private const val INSTALL =
        "if command -v apt-get >/dev/null 2>&1; then export DEBIAN_FRONTEND=noninteractive; apt-get update && apt-get install -y PKGS; " +
            "elif command -v apk >/dev/null 2>&1; then apk add --no-cache PKGS; " +
            "elif command -v dnf >/dev/null 2>&1; then dnf install -y PKGS; " +
            "elif command -v pacman >/dev/null 2>&1; then pacman -Sy --noconfirm PKGS; " +
            "elif command -v zypper >/dev/null 2>&1; then zypper -n install PKGS; fi"
}
