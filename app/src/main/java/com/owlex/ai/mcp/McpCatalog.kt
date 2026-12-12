package com.owlex.ai.mcp

/**
 * Connectors a user can add with one tap. Remote ones are reached over HTTP (MCP
 * "Streamable HTTP"); local ones are programs that run inside the chat's or project's own
 * Linux and talk over stdin/stdout. Each has the service's own logo ([brand], see Brands).
 */
object McpCatalog {

    enum class Runtime(val label: String) { Node("Node.js"), Uv("Python (uv)"), Python("python3") }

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

    /** The bar of fields on the Connectors page. */
    enum class Category(val label: String) {
        Development("Development"), Docs("Docs and knowledge"), Search("Search and web"), Data("Data"),
        Cloud("Cloud"), Productivity("Productivity"), Communication("Communication"), Commerce("Commerce and payments"),
        Finance("Finance"), Design("Design and content"), Ai("AI and media"), Travel("Maps and travel"), Utilities("Utilities")
    }

    enum class Tag(val label: String) { Popular("Popular"), Trending("Trending"), New("New") }

    data class Entry(
        val id: String,
        val name: String,
        val brand: String,
        val description: String,
        val url: String? = null,
        val command: String? = null,
        val runtime: Runtime? = null,
        val fields: List<Field> = emptyList(),
        val category: Category = Category.Utilities,
        /** How widely used, 0..100: the order of "Popular". */
        val pop: Int = 30,
        val trending: Boolean = false,
        val new: Boolean = false
    ) {
        val local: Boolean get() = command != null
        /** Works without the user typing a key. */
        val free: Boolean get() = fields.none { it.required }
        val tags: List<Tag> get() = listOfNotNull(
            Tag.Popular.takeIf { pop >= 70 }, Tag.Trending.takeIf { trending }, Tag.New.takeIf { new }
        )
    }

    private fun bearer(label: String, hint: String, getAt: String, required: Boolean = true) =
        Field("token", label, hint, header = "Authorization", prefix = "Bearer ", required = required, getAt = getAt)

    /** A key a local program reads from [env]. */
    private fun key(env: String, label: String, hint: String, getAt: String? = null, required: Boolean = true) =
        Field(env, label, hint, env = env, required = required, getAt = getAt)

    private fun remote(
        id: String, name: String, brand: String, category: Category, description: String, url: String,
        pop: Int = 30, trending: Boolean = false, new: Boolean = false, fields: List<Field> = emptyList()
    ) = Entry(id, name, brand, description, url = url, fields = fields, category = category, pop = pop, trending = trending, new = new)

    private fun node(
        id: String, name: String, brand: String, category: Category, description: String, command: String,
        pop: Int = 30, trending: Boolean = false, new: Boolean = false, fields: List<Field> = emptyList()
    ) = Entry(id, name, brand, description, command = command, runtime = Runtime.Node, fields = fields, category = category, pop = pop, trending = trending, new = new)

    private fun uv(
        id: String, name: String, brand: String, category: Category, description: String, command: String,
        pop: Int = 30, trending: Boolean = false, new: Boolean = false, fields: List<Field> = emptyList()
    ) = Entry(id, name, brand, description, command = command, runtime = Runtime.Uv, fields = fields, category = category, pop = pop, trending = trending, new = new)

    val entries: List<Entry> = listOf(
        // Development.
        remote("github", "GitHub", "GitHub", Category.Development, "Repositories, issues, pull requests, code search and Actions",
            "https://api.githubcopilot.com/mcp/", pop = 100,
            fields = listOf(bearer("Personal access token", "github_pat_…", "https://github.com/settings/personal-access-tokens"))),
        node("gitlab", "GitLab", "GitLab", Category.Development, "Projects, issues, merge requests and files on GitLab",
            "npx -y @modelcontextprotocol/server-gitlab", pop = 55,
            fields = listOf(
                key("GITLAB_PERSONAL_ACCESS_TOKEN", "Personal access token", "glpat-…", "https://gitlab.com/-/user_settings/personal_access_tokens"),
                key("GITLAB_API_URL", "API address (for your own GitLab)", "https://gitlab.com/api/v4", required = false)
            )),
        uv("git", "Git", "Git", Category.Development, "Read and change Git repositories in this Linux: status, diff, log, commit",
            "uvx mcp-server-git", pop = 70),
        remote("linear", "Linear", "Linear", Category.Productivity, "Issues, projects and comments in your Linear workspace",
            "https://mcp.linear.app/mcp", pop = 75,
            fields = listOf(bearer("API key", "lin_api_…", "https://linear.app/settings/account/security"))),
        node("sentry", "Sentry", "Sentry", Category.Development, "Errors, issues and releases of your Sentry projects",
            "npx -y @sentry/mcp-server@latest", pop = 70,
            fields = listOf(Field("token", "User auth token", "sntryu_…", env = "SENTRY_ACCESS_TOKEN", getAt = "https://sentry.io/settings/account/api/auth-tokens/"))),
        node("playwright", "Playwright", "", Category.Development, "Opens web pages in a real browser: click, type, read and test sites",
            "npx -y @playwright/mcp@0.0.87 --headless --isolated --browser chromium", pop = 85, trending = true),
        node("desktop-commander", "Desktop Commander", "Linux", Category.Development, "Terminal, processes and file edits in your Linux",
            "npx -y @wonderwhy-er/desktop-commander@latest", pop = 55),
        uv("semgrep", "Semgrep", "", Category.Development, "Scans code for bugs and security problems",
            "uvx semgrep-mcp", pop = 35),
        node("circleci", "CircleCI", "CircleCI", Category.Development, "Builds, failed tests and logs of your pipelines",
            "npx -y @circleci/mcp-server-circleci", pop = 25,
            fields = listOf(key("CIRCLECI_TOKEN", "Personal API token", "CCIPAT_…", "https://app.circleci.com/settings/user/tokens"))),
        remote("postman", "Postman", "Postman", Category.Development, "Workspaces, collections, environments and APIs",
            "https://mcp.postman.com/minimal", pop = 45,
            fields = listOf(bearer("API key", "PMAK-…", "https://go.postman.co/settings/me/api-keys"))),
        node("shadcn", "shadcn/ui", "ShadcnUi", Category.Development, "Browse and add shadcn/ui components to your app",
            "npx -y shadcn@latest mcp", pop = 50, trending = true),
        node("nextjs", "Next.js", "NextJs", Category.Development, "Next.js docs, upgrades and help with your Next.js app",
            "npx -y next-devtools-mcp@latest", pop = 45, new = true),
        node("angular", "Angular", "Angular", Category.Development, "Angular best practices, docs search and examples",
            "npx -y @angular/cli mcp", pop = 30, new = true),
        remote("svelte", "Svelte", "Svelte", Category.Development, "Svelte and SvelteKit docs and a code checker",
            "https://mcp.svelte.dev/mcp", pop = 25, new = true),
        remote("socket", "Socket", "Socket", Category.Development, "Security and quality scores of npm, PyPI and other packages",
            "https://mcp.socket.dev/", pop = 20),
        node("e2b", "E2B", "", Category.Development, "Runs code in safe cloud sandboxes",
            "npx -y @e2b/mcp-server", pop = 30,
            fields = listOf(key("E2B_API_KEY", "API key", "e2b_…", "https://e2b.dev/dashboard?tab=keys"))),
        uv("pagerduty", "PagerDuty", "PagerDuty", Category.Development, "Incidents, on-call schedules and services",
            "uvx pagerduty-mcp", pop = 20,
            fields = listOf(key("PAGERDUTY_USER_API_KEY", "User API key", "u+…", "https://support.pagerduty.com/main/docs/api-access-keys"))),
        node("n8n", "n8n", "N8n", Category.Development, "Knows every n8n node and helps build workflows",
            "npx -y n8n-mcp", pop = 45, trending = true),

        // Docs and knowledge.
        remote("context7", "Context7", "", Category.Docs, "Up-to-date docs and code examples of any library",
            "https://mcp.context7.com/mcp", pop = 95, trending = true,
            fields = listOf(Field("token", "API key (optional, for higher limits)", "ctx7sk-…", header = "CONTEXT7_API_KEY", required = false, getAt = "https://context7.com/dashboard"))),
        remote("deepwiki", "DeepWiki", "", Category.Docs, "Ask about any public GitHub repository and read its wiki",
            "https://mcp.deepwiki.com/mcp", pop = 70, trending = true),
        remote("gitmcp", "GitMCP", "GitHub", Category.Docs, "Docs and code of any GitHub project",
            "https://gitmcp.io/docs", pop = 40),
        remote("microsoft-learn", "Microsoft Learn", "", Category.Docs, "Official Microsoft and Azure documentation",
            "https://learn.microsoft.com/api/mcp", pop = 55),
        remote("aws-knowledge", "AWS Knowledge", "", Category.Docs, "AWS docs, best practices and what each region offers",
            "https://knowledge-mcp.global.api.aws", pop = 50),
        remote("cloudflare-docs", "Cloudflare Docs", "Cloudflare", Category.Docs, "Up-to-date answers from Cloudflare's documentation",
            "https://docs.mcp.cloudflare.com/mcp", pop = 40),
        remote("astro-docs", "Astro Docs", "Astro", Category.Docs, "The Astro framework's current documentation",
            "https://mcp.docs.astro.build/mcp", pop = 20),
        uv("wikipedia", "Wikipedia", "Wikipedia", Category.Docs, "Search and read Wikipedia articles in many languages",
            "uvx wikipedia-mcp", pop = 50),
        uv("arxiv", "arXiv", "Arxiv", Category.Docs, "Search and read research papers",
            "uvx arxiv-mcp-server", pop = 40),

        // Search and web.
        node("brave-search", "Brave Search", "Brave", Category.Search, "Search the web, news, images and videos",
            "npx -y @brave/brave-search-mcp-server", pop = 80,
            fields = listOf(Field("token", "API key", "BSA…", env = "BRAVE_API_KEY", getAt = "https://api-dashboard.search.brave.com/app/keys"))),
        uv("duckduckgo", "DuckDuckGo", "DuckDuckGo", Category.Search, "Search the web and read pages, free and with no key",
            // With its browser backend: Chrome's TLS fingerprint, or DuckDuckGo blocks the searches.
            "uvx --from 'duckduckgo-mcp-server[browser]' duckduckgo-mcp-server", pop = 70),
        remote("exa", "Exa", "", Category.Search, "Search built for AI: web, code and companies",
            "https://mcp.exa.ai/mcp", pop = 75, trending = true),
        node("tavily", "Tavily", "", Category.Search, "Search, extract and crawl the web",
            "npx -y tavily-mcp@latest", pop = 70,
            fields = listOf(key("TAVILY_API_KEY", "API key", "tvly-…", "https://app.tavily.com/home"))),
        node("perplexity", "Perplexity", "Perplexity", Category.Search, "Answers with sources from Perplexity's search",
            "npx -y @perplexity-ai/mcp-server", pop = 70,
            fields = listOf(key("PERPLEXITY_API_KEY", "API key", "pplx-…", "https://www.perplexity.ai/account/api/keys"))),
        uv("kagi", "Kagi", "Kagi", Category.Search, "Kagi search and page summaries",
            "uvx kagimcp", pop = 20,
            fields = listOf(key("KAGI_API_KEY", "API key", "…", "https://kagi.com/settings?p=api"))),
        node("firecrawl", "Firecrawl", "", Category.Search, "Scrape, crawl and search sites into clean Markdown",
            "npx -y firecrawl-mcp", pop = 75, trending = true,
            fields = listOf(key("FIRECRAWL_API_KEY", "API key", "fc-…", "https://www.firecrawl.dev/app/api-keys"))),
        remote("apify", "Apify", "", Category.Search, "Thousands of ready scrapers: Google Maps, Instagram, Amazon and more",
            "https://mcp.apify.com", pop = 45,
            fields = listOf(bearer("API token", "apify_api_…", "https://console.apify.com/settings/integrations"))),
        uv("fetch", "Fetch", "Mcp", Category.Search, "Reads web pages as clean text",
            "uvx mcp-server-fetch", pop = 60),
        node("youtube-transcript", "YouTube Transcripts", "YouTube", Category.Search, "Reads the transcript of a YouTube video",
            "npx -y @kimtaeyoon83/mcp-server-youtube-transcript", pop = 45),
        node("browserbase", "Browserbase", "", Category.Search, "Cloud browsers that open, read and act on web pages",
            "npx -y @browserbasehq/mcp-server-browserbase", pop = 30,
            fields = listOf(
                key("BROWSERBASE_API_KEY", "API key", "bb_live_…", "https://www.browserbase.com/settings"),
                key("BROWSERBASE_PROJECT_ID", "Project ID", "…")
            )),

        // Data.
        remote("supabase", "Supabase", "Supabase", Category.Data, "Databases, tables, SQL, edge functions and logs of your projects",
            "https://mcp.supabase.com/mcp", pop = 80,
            fields = listOf(bearer("Personal access token", "sbp_…", "https://supabase.com/dashboard/account/tokens"))),
        remote("neon", "Neon", "Neon", Category.Data, "Serverless Postgres: projects, branches and SQL",
            "https://mcp.neon.tech/mcp", pop = 55,
            fields = listOf(bearer("API key", "napi_…", "https://console.neon.tech/app/settings/api-keys"))),
        node("postgres", "PostgreSQL", "PostgreSQL", Category.Data, "Read-only SQL on a Postgres database: tables and queries",
            "npx -y @modelcontextprotocol/server-postgres \"\$DATABASE_URL\"", pop = 65,
            fields = listOf(key("DATABASE_URL", "Connection address", "postgresql://user:password@host:5432/db"))),
        uv("sqlite", "SQLite", "SQLite", Category.Data, "A SQLite database in your Linux (/root/owly.db): tables, queries, notes",
            "uvx --with 'mcp<1.20' --with 'pydantic<2.12' mcp-server-sqlite --db-path /root/owly.db", pop = 50),
        uv("mysql", "MySQL", "MySQL", Category.Data, "Tables and SQL queries on a MySQL database",
            "uvx --from mysql-mcp-server mysql_mcp_server", pop = 45,
            fields = listOf(
                key("MYSQL_HOST", "Host", "db.example.com"),
                key("MYSQL_USER", "User", "root"),
                key("MYSQL_PASSWORD", "Password", "…"),
                key("MYSQL_DATABASE", "Database", "shop")
            )),
        node("mongodb", "MongoDB", "MongoDB", Category.Data, "Collections, documents, queries and Atlas",
            "npx -y mongodb-mcp-server@latest", pop = 55,
            fields = listOf(key("MDB_MCP_CONNECTION_STRING", "Connection string", "mongodb+srv://…"))),
        uv("redis", "Redis", "Redis", Category.Data, "Keys, hashes, lists, streams and search in Redis",
            "uvx --from redis-mcp-server@latest redis-mcp-server --url \"\$REDIS_URL\"", pop = 40,
            fields = listOf(key("REDIS_URL", "Address", "redis://default:password@host:6379"))),
        node("elasticsearch", "Elasticsearch", "Elasticsearch", Category.Data, "Indices, mappings and searches",
            "npx -y @elastic/mcp-server-elasticsearch", pop = 30,
            fields = listOf(key("ES_URL", "Address", "https://…:9200"), key("ES_API_KEY", "API key", "…"))),
        uv("clickhouse", "ClickHouse", "ClickHouse", Category.Data, "Databases, tables and fast SQL on ClickHouse",
            "uvx mcp-clickhouse", pop = 30,
            fields = listOf(key("CLICKHOUSE_HOST", "Host", "….clickhouse.cloud"), key("CLICKHOUSE_USER", "User", "default"), key("CLICKHOUSE_PASSWORD", "Password", "…"))),
        uv("duckdb", "DuckDB", "DuckDB", Category.Data, "Fast SQL on CSV, Parquet and JSON files in your Linux",
            "uvx mcp-server-motherduck --db-path :memory:", pop = 30),
        node("pinecone", "Pinecone", "", Category.Data, "Vector indexes: search, add records and read Pinecone's docs",
            "npx -y @pinecone-database/mcp", pop = 35,
            fields = listOf(key("PINECONE_API_KEY", "API key", "pcsk_…", "https://app.pinecone.io/"))),
        uv("qdrant", "Qdrant", "Qdrant", Category.Data, "Store and find memories in a Qdrant vector database",
            "uvx mcp-server-qdrant", pop = 30,
            fields = listOf(
                key("QDRANT_URL", "Address", "https://….qdrant.io:6333"),
                key("QDRANT_API_KEY", "API key", "…", required = false),
                key("COLLECTION_NAME", "Collection", "owly")
            )),
        uv("chroma", "Chroma", "", Category.Data, "A local Chroma vector database for documents and search",
            "uvx chroma-mcp", pop = 30),
        uv("neo4j", "Neo4j", "Neo4j", Category.Data, "Graph schema and Cypher queries",
            "uvx mcp-neo4j-cypher", pop = 30,
            fields = listOf(key("NEO4J_URI", "Address", "neo4j+s://….databases.neo4j.io"), key("NEO4J_USERNAME", "User", "neo4j"), key("NEO4J_PASSWORD", "Password", "…"))),
        uv("meilisearch", "Meilisearch", "Meilisearch", Category.Data, "Indexes, documents and searches",
            "uvx meilisearch-mcp", pop = 20,
            fields = listOf(key("MEILI_HTTP_ADDR", "Address", "https://…"), key("MEILI_MASTER_KEY", "Key", "…"))),
        node("upstash", "Upstash", "Upstash", Category.Data, "Serverless Redis databases, backups and usage",
            "npx -y @upstash/mcp-server run \"\$UPSTASH_EMAIL\" \"\$UPSTASH_API_KEY\"", pop = 25,
            fields = listOf(key("UPSTASH_EMAIL", "Account email", "you@example.com"), key("UPSTASH_API_KEY", "Management API key", "…", "https://console.upstash.com/account/api"))),
        uv("appwrite", "Appwrite", "Appwrite", Category.Data, "Databases, users, storage and functions of an Appwrite project",
            "uvx mcp-server-appwrite", pop = 20,
            fields = listOf(
                key("APPWRITE_ENDPOINT", "Endpoint", "https://cloud.appwrite.io/v1"),
                key("APPWRITE_PROJECT_ID", "Project ID", "…"),
                key("APPWRITE_API_KEY", "API key", "standard_…")
            )),
        node("prisma", "Prisma", "Prisma", Category.Data, "Database migrations and Prisma Postgres",
            "npx -y prisma mcp", pop = 35),
        remote("posthog", "PostHog", "PostHog", Category.Data, "Product analytics, insights, feature flags and errors",
            "https://mcp.posthog.com/mcp", pop = 40, trending = true,
            fields = listOf(bearer("Personal API key", "phx_…", "https://app.posthog.com/settings/user-api-keys"))),

        // Cloud.
        node("netlify", "Netlify", "Netlify", Category.Cloud, "Create, deploy and manage Netlify sites",
            "npx -y @netlify/mcp", pop = 45,
            fields = listOf(key("NETLIFY_PERSONAL_ACCESS_TOKEN", "Personal access token", "nfp_…", "https://app.netlify.com/user/applications#personal-access-tokens"))),
        remote("render", "Render", "Render", Category.Cloud, "Services, deploys, logs and databases on Render",
            "https://mcp.render.com/mcp", pop = 35,
            fields = listOf(bearer("API key", "rnd_…", "https://dashboard.render.com/u/settings#api-keys"))),
        node("heroku", "Heroku", "", Category.Cloud, "Apps, dynos, add-ons and logs on Heroku",
            "npx -y @heroku/mcp-server", pop = 30,
            fields = listOf(key("HEROKU_API_KEY", "API key", "HRKU-…", "https://dashboard.heroku.com/account"))),
        node("digitalocean", "DigitalOcean", "DigitalOcean", Category.Cloud, "Apps, droplets, databases and domains",
            "npx -y @digitalocean/mcp", pop = 35,
            fields = listOf(key("DIGITALOCEAN_API_TOKEN", "API token", "dop_v1_…", "https://cloud.digitalocean.com/account/api/tokens"))),
        node("kubernetes", "Kubernetes", "Kubernetes", Category.Cloud, "Pods, deployments, logs and Helm (uses /root/.kube/config)",
            "npx -y mcp-server-kubernetes", pop = 40),

        // Productivity.
        node("notion", "Notion", "Notion", Category.Productivity, "Search, read and write pages and databases",
            "npx -y @notionhq/notion-mcp-server", pop = 90,
            fields = listOf(Field("token", "Integration secret", "ntn_…", env = "NOTION_TOKEN", getAt = "https://www.notion.so/profile/integrations"))),
        uv("atlassian", "Jira and Confluence", "Atlassian", Category.Productivity, "Jira issues and Confluence pages",
            "uvx mcp-atlassian", pop = 70,
            fields = listOf(
                key("JIRA_URL", "Jira address", "https://you.atlassian.net"),
                key("JIRA_USERNAME", "Email", "you@example.com"),
                key("JIRA_API_TOKEN", "API token", "ATATT…", "https://id.atlassian.com/manage-profile/security/api-tokens"),
                key("CONFLUENCE_URL", "Confluence address (optional)", "https://you.atlassian.net/wiki", required = false),
                key("CONFLUENCE_USERNAME", "Confluence email (optional)", "you@example.com", required = false),
                key("CONFLUENCE_API_TOKEN", "Confluence API token (optional)", "ATATT…", required = false)
            )),
        node("trello", "Trello", "Trello", Category.Productivity, "Boards, lists and cards",
            "npx -y @delorenj/mcp-server-trello", pop = 35,
            fields = listOf(key("TRELLO_API_KEY", "API key", "…", "https://trello.com/power-ups/admin"), key("TRELLO_TOKEN", "Token", "ATTA…"))),
        node("asana", "Asana", "Asana", Category.Productivity, "Tasks, projects and comments",
            "npx -y @roychri/mcp-server-asana", pop = 35,
            fields = listOf(key("ASANA_ACCESS_TOKEN", "Personal access token", "2/…", "https://app.asana.com/0/my-apps"))),
        node("todoist", "Todoist", "Todoist", Category.Productivity, "Add, find, finish and change your tasks",
            "npx -y @abhiz123/todoist-mcp-server", pop = 35,
            fields = listOf(key("TODOIST_API_TOKEN", "API token", "…", "https://app.todoist.com/app/settings/integrations/developer"))),
        node("monday", "monday.com", "", Category.Productivity, "Boards, items, updates and people",
            "npx -y @mondaydotcomorg/monday-api-mcp@latest -t \"\$MONDAY_TOKEN\"", pop = 30,
            fields = listOf(key("MONDAY_TOKEN", "API token", "eyJ…", "https://auth.monday.com/users/sign_in_new"))),
        node("airtable", "Airtable", "Airtable", Category.Productivity, "Bases, tables and records",
            "npx -y airtable-mcp-server", pop = 45,
            fields = listOf(key("AIRTABLE_API_KEY", "Personal access token", "pat…", "https://airtable.com/create/tokens"))),
        node("excel", "Excel", "", Category.Productivity, "Read and write .xlsx sheets in your Linux",
            "npx -y @negokaz/excel-mcp-server", pop = 40),
        uv("word", "Word", "", Category.Productivity, "Create and edit .docx documents in your Linux",
            "uvx --from office-word-mcp-server word_mcp_server", pop = 35),
        uv("powerpoint", "PowerPoint", "", Category.Productivity, "Create .pptx presentations in your Linux",
            "uvx --from office-powerpoint-mcp-server ppt_mcp_server", pop = 30),
        uv("markitdown", "MarkItDown", "Markdown", Category.Productivity, "Turns PDF, Word, Excel, PowerPoint and more into Markdown",
            "uvx markitdown-mcp", pop = 50, trending = true),
        node("obsidian", "Notes folder", "Obsidian", Category.Productivity, "Markdown notes in /root/notes, like an Obsidian vault",
            "sh -c 'mkdir -p /root/notes && exec npx -y mcp-obsidian /root/notes'", pop = 35),
        node("hubspot", "HubSpot", "HubSpot", Category.Productivity, "Contacts, companies, deals and notes in your CRM",
            "npx -y @hubspot/mcp-server", pop = 45,
            fields = listOf(key("PRIVATE_APP_ACCESS_TOKEN", "Private app token", "pat-…", "https://developers.hubspot.com/docs/api/private-apps"))),
        remote("intercom", "Intercom", "Intercom", Category.Communication, "Conversations and contacts of your support inbox",
            "https://mcp.intercom.com/mcp", pop = 25,
            fields = listOf(bearer("Access token", "dG9r…", "https://app.intercom.com/a/apps/_/developer-hub"))),

        // Communication.
        node("slack", "Slack", "", Category.Communication, "Channels, messages, threads and people",
            "npx -y @modelcontextprotocol/server-slack", pop = 75,
            fields = listOf(
                key("SLACK_BOT_TOKEN", "Bot token", "xoxb-…", "https://api.slack.com/apps"),
                key("SLACK_TEAM_ID", "Workspace ID", "T…")
            )),
        node("discord", "Discord", "Discord", Category.Communication, "Read and send messages in your Discord servers",
            "npx -y mcp-discord", pop = 40,
            fields = listOf(key("DISCORD_TOKEN", "Bot token", "…", "https://discord.com/developers/applications"))),
        node("twilio", "Twilio", "", Category.Communication, "SMS, calls and every Twilio API",
            "npx -y @twilio-alpha/mcp \"\$TWILIO_ACCOUNT_SID/\$TWILIO_API_KEY:\$TWILIO_API_SECRET\"", pop = 30,
            fields = listOf(
                key("TWILIO_ACCOUNT_SID", "Account SID", "AC…", "https://console.twilio.com/"),
                key("TWILIO_API_KEY", "API key SID", "SK…"),
                key("TWILIO_API_SECRET", "API key secret", "…")
            )),
        node("mailgun", "Mailgun", "Mailgun", Category.Communication, "Send email and read delivery stats",
            "npx -y @mailgun/mcp-server", pop = 20,
            fields = listOf(key("MAILGUN_API_KEY", "API key", "key-…", "https://app.mailgun.com/settings/api_security"))),

        // Commerce and payments.
        remote("stripe", "Stripe", "Stripe", Category.Commerce, "Customers, payments, products, invoices and Stripe's docs",
            "https://mcp.stripe.com", pop = 70,
            fields = listOf(bearer("Secret or restricted key", "sk_… or rk_…", "https://dashboard.stripe.com/apikeys"))),
        node("paypal", "PayPal", "PayPal", Category.Commerce, "Invoices, orders, products and disputes",
            "npx -y @paypal/mcp --tools=all", pop = 45,
            fields = listOf(
                key("PAYPAL_ACCESS_TOKEN", "Access token", "A21…", "https://developer.paypal.com/dashboard/"),
                key("PAYPAL_ENVIRONMENT", "Environment (SANDBOX or PRODUCTION)", "SANDBOX")
            )),
        node("square", "Square", "Square", Category.Commerce, "Payments, orders, catalog and customers",
            "npx -y square-mcp-server start", pop = 25,
            fields = listOf(key("ACCESS_TOKEN", "Access token", "EAAA…", "https://developer.squareup.com/apps"))),
        node("shopify-dev", "Shopify Dev", "Shopify", Category.Commerce, "Shopify's API docs and GraphQL schemas for building apps",
            "npx -y @shopify/dev-mcp@latest", pop = 40),

        // Finance.
        remote("coingecko", "CoinGecko", "", Category.Finance, "Live crypto prices, markets and history, free",
            "https://mcp.api.coingecko.com/mcp", pop = 40, trending = true),
        uv("alpaca", "Alpaca", "", Category.Finance, "Stock and crypto quotes and trading (paper trading by default)",
            "uvx alpaca-mcp-server", pop = 25,
            fields = listOf(
                key("ALPACA_API_KEY", "API key", "PK…", "https://app.alpaca.markets/paper/dashboard/overview"),
                key("ALPACA_SECRET_KEY", "Secret key", "…")
            )),

        // Design and content.
        node("figma", "Figma", "Figma", Category.Design, "Reads Figma designs so Owly can build them in code",
            "npx -y figma-developer-mcp --stdio", pop = 75, trending = true,
            fields = listOf(key("FIGMA_API_KEY", "Personal access token", "figd_…", "https://www.figma.com/developers/api#access-tokens"))),
        node("webflow", "Webflow", "Webflow", Category.Design, "Sites, pages and CMS collections",
            "npx -y webflow-mcp-server@latest", pop = 25,
            fields = listOf(key("WEBFLOW_TOKEN", "API token", "…", "https://developers.webflow.com/data/reference/authentication"))),
        node("contentful", "Contentful", "Contentful", Category.Design, "Entries, assets and content types",
            "npx -y @contentful/mcp-server", pop = 20,
            fields = listOf(
                key("CONTENTFUL_MANAGEMENT_ACCESS_TOKEN", "Management token", "CFPAT-…", "https://app.contentful.com/account/profile/cma_tokens"),
                key("SPACE_ID", "Space ID", "…")
            )),

        // AI and media.
        remote("huggingface", "Hugging Face", "HuggingFace", Category.Ai, "Search models, datasets, Spaces and papers",
            "https://huggingface.co/mcp", pop = 65,
            fields = listOf(bearer("Access token (optional)", "hf_…", "https://huggingface.co/settings/tokens", required = false))),
        uv("elevenlabs", "ElevenLabs", "ElevenLabs", Category.Ai, "Text to speech, voices and sound effects",
            "uvx elevenlabs-mcp", pop = 40,
            fields = listOf(key("ELEVENLABS_API_KEY", "API key", "sk_…", "https://elevenlabs.io/app/settings/api-keys"))),
        node("deepl", "DeepL", "DeepL", Category.Ai, "Translation and rephrasing with DeepL",
            "npx -y deepl-mcp-server", pop = 30,
            fields = listOf(key("DEEPL_API_KEY", "API key", "…:fx", "https://www.deepl.com/your-account/keys"))),
        node("sequential-thinking", "Sequential Thinking", "Mcp", Category.Ai, "Step-by-step thinking for hard problems",
            "npx -y @modelcontextprotocol/server-sequential-thinking", pop = 65),
        node("memory", "Memory", "Mcp", Category.Ai, "A knowledge graph Owly keeps between conversations",
            "npx -y @modelcontextprotocol/server-memory", pop = 60),

        // Maps and travel.
        node("google-maps", "Google Maps", "GoogleMaps", Category.Travel, "Places, directions, distances and addresses",
            "npx -y @modelcontextprotocol/server-google-maps", pop = 45,
            fields = listOf(key("GOOGLE_MAPS_API_KEY", "API key", "AIza…", "https://console.cloud.google.com/google/maps-apis/credentials"))),
        node("mapbox", "Mapbox", "Mapbox", Category.Travel, "Geocoding, directions, travel times and map images",
            "npx -y @mapbox/mcp-server", pop = 25,
            fields = listOf(key("MAPBOX_ACCESS_TOKEN", "Access token", "pk.…", "https://account.mapbox.com/access-tokens/"))),
        node("airbnb", "Airbnb", "Airbnb", Category.Travel, "Search stays and read listings, no key",
            "npx -y @openbnb/mcp-server-airbnb --ignore-robots-txt", pop = 40, trending = true),
        remote("kiwi", "Kiwi.com", "", Category.Travel, "Search flights and prices, no key",
            "https://mcp.kiwi.com", pop = 30, new = true),

        // Utilities.
        node("filesystem", "Filesystem", "Linux", Category.Utilities, "Read, write, move and search files in /root of this Linux",
            "npx -y @modelcontextprotocol/server-filesystem /root", pop = 75),
        uv("time", "Time", "Mcp", Category.Utilities, "Current time and conversions between time zones",
            "uvx mcp-server-time", pop = 50),
        uv("calculator", "Calculator", "Mcp", Category.Utilities, "Exact math, so numbers are never guessed",
            "uvx mcp-server-calculator", pop = 20),
        node("everything", "Everything (test)", "Mcp", Category.Utilities, "A test server with every MCP feature, to try connectors",
            "npx -y @modelcontextprotocol/server-everything", pop = 5)
    )

    fun byId(id: String): Entry? = entries.firstOrNull { it.id == id }

    /** Installs [runtime] in a Linux if it is missing (any of the app's distros). */
    fun setupOf(runtime: Runtime): String = when (runtime) {
        // Node.js 20 or newer: the official build from nodejs.org (one download of about 30 MB);
        // apt's own only when the download fails: its nodejs and npm are hundreds of packages,
        // which took most of an hour in proot.
        Runtime.Node -> "${checkOf(runtime)} || { " +
            "command -v curl >/dev/null 2>&1 || { " + INSTALL.replace("PKGS", "curl ca-certificates") + " ; } ; " +
            "a=\$(uname -m); case \$a in aarch64|arm64) a=arm64;; x86_64|amd64) a=x64;; armv7l|armv8l) a=armv7l;; esac; " +
            "f=\$(curl -fsSL https://nodejs.org/dist/latest-v22.x/SHASUMS256.txt | grep -o \"node-v[0-9.]*-linux-\$a.tar.gz\" | head -n 1); " +
            "echo \"Downloading \$f\"; curl -fSL --progress-bar https://nodejs.org/dist/latest-v22.x/\$f | tar -xz -C /usr/local --strip-components=1 ; " +
            "hash -r; } ; ${checkOf(runtime)} || { " + INSTALL.replace("PKGS", "nodejs npm") + " ; } ; node -v"
        // Many images (Ubuntu, Debian slim) have no python3 at all: uv's own Python 3.12 becomes
        // python3, python, pip3 and pip, and pip may install into it.
        Runtime.Python -> "export PATH=/root/.local/bin:\$PATH; command -v python3 >/dev/null 2>&1 || { " +
            "uv python install 3.12 && P=\$(uv python find 3.12) && ln -sf \"\$P\" /usr/local/bin/python3 && ln -sf \"\$P\" /usr/local/bin/python && " +
            "rm -f \"\$(dirname \"\$P\")\"/../lib/python3.12/EXTERNALLY-MANAGED ; " +
            "printf '#!/bin/sh\\nexec python3 -m pip \"\$@\"\\n' > /usr/local/bin/pip3 && chmod +x /usr/local/bin/pip3 && ln -sf pip3 /usr/local/bin/pip ; }"
        Runtime.Uv -> "export PATH=/root/.local/bin:\$PATH; command -v uvx >/dev/null 2>&1 || { " +
            "command -v curl >/dev/null 2>&1 || { " + INSTALL.replace("PKGS", "curl ca-certificates") + " ; }; " +
            "curl -LsSf https://astral.sh/uv/install.sh | sh ; }; " +
            // When astral.sh cannot be reached or its installer fails: uv's own static build
            // straight from its GitHub releases.
            "command -v uvx >/dev/null 2>&1 || { a=\$(uname -m); case \$a in aarch64|arm64) t=uv-aarch64-unknown-linux-musl;; " +
            "x86_64|amd64) t=uv-x86_64-unknown-linux-musl;; *) t=uv-armv7-unknown-linux-musleabihf;; esac; mkdir -p /root/.local/bin && " +
            "curl -fSL --progress-bar https://github.com/astral-sh/uv/releases/latest/download/\$t.tar.gz | tar -xz -C /root/.local/bin --strip-components=1 ; }"
    }

    /** Is [runtime] there? Exits 0 when it is. */
    fun checkOf(runtime: Runtime): String = when (runtime) {
        Runtime.Node -> "command -v npx >/dev/null 2>&1 && [ \"\$(node -p 'process.versions.node.split(\".\")[0]' 2>/dev/null || echo 0)\" -ge 20 ]"
        Runtime.Uv -> "export PATH=/root/.local/bin:\$PATH; command -v uvx >/dev/null 2>&1"
        Runtime.Python -> "command -v python3 >/dev/null 2>&1"
    }

    private const val INSTALL = "export DEBIAN_FRONTEND=noninteractive; apt-get update && apt-get install -y PKGS"

    /** The version of [runtime] in a Linux, one line ("v22.12.0", "Python 3.12.8"). */
    fun versionOf(runtime: Runtime): String = when (runtime) {
        Runtime.Node -> "node -v"
        Runtime.Uv -> "export PATH=/root/.local/bin:\$PATH; uv --version"
        Runtime.Python -> "python3 --version"
    }

    /** Takes [runtime] away, so its setup installs it whole again. */
    fun removeOf(runtime: Runtime): String = when (runtime) {
        Runtime.Node -> "rm -rf /usr/local/bin/node /usr/local/bin/npm /usr/local/bin/npx /usr/local/bin/corepack /usr/local/lib/node_modules/npm /usr/local/lib/node_modules/corepack"
        Runtime.Uv -> "rm -f /root/.local/bin/uv /root/.local/bin/uvx"
        Runtime.Python -> "rm -f /usr/local/bin/python3 /usr/local/bin/python /usr/local/bin/pip3 /usr/local/bin/pip"
    }

    /** Playwright's Chromium, the version Playwright's connector uses, with what it needs from apt. */
    const val PLAYWRIGHT = "1.66.0-alpha-2026-12-10"
    const val CHROMIUM_SETUP = "npx -y playwright@$PLAYWRIGHT install --with-deps chromium"
    const val CHROMIUM_CHECK = "ls -d /root/.cache/ms-playwright/chromium-* >/dev/null 2>&1"
    const val CHROMIUM_VERSION = "ls -d /root/.cache/ms-playwright/chromium-* 2>/dev/null | head -n 1 | sed 's/.*chromium-/build /'"
}
