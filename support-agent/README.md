# support-agent

A fully autonomous Spring AI **email support agent**. It watches a sandbox inbox for new customer emails, hands each one to an LLM wired up with the tools exposed by [`mcp-server`](../mcp-server/README.md), lets the model resolve the case end to end — identify the customer, investigate, decide, act — and emails a drafted reply back, with zero human in the loop.

## What it does

1. **[`InboxMonitor`](src/main/java/dev/ilkin/ai/support/agent/service/InboxMonitor.java)** polls a [Mailpit](https://mailpit.axllent.org/) inbox on a fixed interval for unread mail.
2. Each new message is converted to an [`IncomingEmail`](src/main/java/dev/ilkin/ai/support/agent/model/IncomingEmail.java) and handed to an [`EmailHandler`](src/main/java/dev/ilkin/ai/support/agent/service/EmailHandler.java).
3. **[`AgentEmailHandler`](src/main/java/dev/ilkin/ai/support/agent/service/AgentEmailHandler.java)** (the active handler) passes it to **[`SupportAgent`](src/main/java/dev/ilkin/ai/support/agent/service/SupportAgent.java)**, which wraps a Spring AI `ChatClient` given every MCP tool `mcp-server` publishes. The model reads the email, calls whatever tools it needs, decides on a resolution, and returns a structured [`AgentResponse`](src/main/java/dev/ilkin/ai/support/agent/model/AgentResponse.java) (customer-facing reply + internal summary).
4. **[`SupportMailSender`](src/main/java/dev/ilkin/ai/support/agent/service/SupportMailSender.java)** emails the drafted reply back to the customer over SMTP, threaded onto the original message.
5. If anything fails, the message is left unread so the next poll retries it.

No orchestration logic lives in this codebase for *what* to do with an email — that is entirely delegated to the LLM via the system prompt and the MCP tools. This app's job is plumbing: find mail, hand it to the model, send what comes back.

## Tech stack

- Java 25, Spring Boot 4.1.0, Spring AI 2.0.0
- `spring-ai-starter-mcp-client` (Streamable HTTP) + `spring-ai-starter-model-openai`
- `spring-boot-starter-mail` for SMTP
- [Mailpit](https://mailpit.axllent.org/) as a sandbox SMTP server + REST API (no real email provider involved)
- Maven (wrapper included)

## Architecture

```
dev.ilkin.ai.support.agent
├── SupportAgentApplication     @EnableScheduling, @ConfigurationPropertiesScan
├── client/
│   ├── MailpitClient           REST wrapper over the Mailpit API (list/get/mark-read)
│   └── dto/                    Mailpit JSON records
├── config/InboxProperties      support-agent.inbox.* config
├── controller/SeedMailController   POST /seed-mail — inject a test email
├── model/
│   ├── IncomingEmail            Framework-agnostic email representation
│   └── AgentResponse             LLM's structured output (reply + operator summary)
└── service/
    ├── EmailHandler              Strategy interface
    ├── InboxMonitor               Scheduled poll loop
    ├── LoggingEmailHandler         Baseline handler (logs only)
    ├── AgentEmailHandler          @Primary — hands email to the LLM, sends the reply
    ├── SupportAgent                ChatClient + MCP tools + system prompt
    └── SupportMailSender           Sends the threaded reply over SMTP
```

## How mail flows through Mailpit

Mailpit plays two roles at once, both against the same container:

- **SMTP (`localhost:1025`)** — the agent sends mail here: both the test emails seeded via `/seed-mail` and the replies it drafts.
- **REST API (`localhost:8025`)** — the agent reads mail here: `InboxMonitor` searches for `is:unread to:<support address> !from:<support address>` (so its own sent replies are never picked back up), and fetching a message marks it read on the server — that's the entire read-tracking mechanism. On handler failure, the message is explicitly flipped back to unread for retry.
- **Web UI (`http://localhost:8025`)** — browse the whole conversation (inbound email + the agent's reply) visually.

## The agent's instructions

The system prompt ([`support-agent-system.st`](src/main/resources/prompts/support-agent-system.st)) tells the model it is an autonomous mailbox worker whose *only* window into company data is the MCP tools — it must never invent customer data, order numbers, or policy. It prescribes a fixed workflow:

1. Identify the sender (`lookup_customer_by_email`) before anything else.
2. Classify intent and sentiment from the email itself.
3. Gather facts with the read-only tools — orders/payments, duplicate-charge check, warranty check, ticket history.
4. Decide a resolution grounded strictly in what the tools returned. A refund is only issued when the data justifies it (a confirmed duplicate charge, or an in-warranty failure); for a duplicate charge, refund exactly one charge, tied to that charge's transaction reference.
5. Always finish by calling `log_support_ticket` — this is the system of record and must never be skipped.

Output contract: `replyBody`/`replySubject` must be a ready-to-send email in the customer's language and tone (no placeholders, no mention of tools/tickets/AI), and `operatorSummary` is a short internal note for whoever is watching the logs.

## Configuration

[`src/main/resources/application.properties`](src/main/resources/application.properties):

| Property | Value | Meaning |
|---|---|---|
| `spring.ai.openai.api-key` | `${OPENAI_API_KEY}` | **Required** — see below |
| `spring.mail.host` / `port` | `localhost` / `1025` | SMTP, points at Mailpit |
| `support-agent.inbox.base-url` | `http://localhost:8025` | Mailpit REST API |
| `support-agent.inbox.address` | `support@example.com` | The monitored/from mailbox |
| `support-agent.inbox.poll-interval` | `10000` | Poll frequency, ms |
| `support-agent.inbox.batch-size` | `50` | Max unread messages pulled per poll |
| `spring.ai.mcp.client.streamable-http.connections.support-agent.url` | `http://localhost:8090` | `mcp-server`'s base URL |
| `spring.ai.mcp.client.streamable-http.connections.support-agent.endpoint` | `/mcp` | MCP endpoint path |

No `server.port` is set, so this app runs on Spring Boot's default **`8080`**.

### Environment variables

| Variable | Required | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | Yes | Spring AI's OpenAI chat model used to drive `SupportAgent` |

## Running it

**`mcp-server` must be running first** — the MCP client connection is established at startup, so `support-agent` needs `http://localhost:8090/mcp` reachable before it boots. See [`mcp-server`'s README](../mcp-server/README.md).

```bash
# 1. Start mcp-server (in its own terminal) — see mcp-server/README.md

# 2. Set your API key and start this app
export OPENAI_API_KEY=sk-...        # macOS/Linux
# $env:OPENAI_API_KEY = "sk-..."    # Windows PowerShell

cd support-agent
./mvnw spring-boot:run              # macOS/Linux
mvnw.cmd spring-boot:run            # Windows
```

Docker Compose (Mailpit) auto-starts with the app via `spring-boot-docker-compose`, bringing up:

- SMTP on `localhost:1025`
- Mailpit REST API + web UI on `http://localhost:8025`

The Spring app itself listens on `http://localhost:8080`.

### Try it end to end

Seed a test email (use one of the customers from `mcp-server`'s seed data to hit a real scenario, e.g. `sarah.mitchell@example.com` for the repeat cracked-jug case):

```bash
curl -X POST "http://localhost:8080/seed-mail" \
  --data-urlencode "from=sarah.mitchell@example.com" \
  --data-urlencode "subject=Blender jug cracked again" \
  --data-urlencode "body=Hi, this is the third time the jug on my blender has cracked. Can you help?"
```

`from`, `subject`, and `body` all have sane defaults if omitted. Then:

- Watch the app logs — the agent's tool calls and resolution summary are logged as it works.
- Open `http://localhost:8025` to see the original email and the agent's reply appear in the same thread.
- Within `poll-interval` (10s by default) the message is picked up automatically; no manual trigger is needed.

## Notes

- `support-agent/data/` holds Mailpit's on-disk database (`mailpit.db`) and is git-ignored — it's runtime state, not source.
- `LoggingEmailHandler` is kept as the non-LLM baseline implementation of `EmailHandler`; `AgentEmailHandler` is marked `@Primary` so it's the one actually wired into `InboxMonitor`. Swap the `@Primary` annotation if you want to fall back to logging-only behavior.