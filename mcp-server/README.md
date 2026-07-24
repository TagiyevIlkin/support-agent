# mcp-server

A Spring AI **MCP server** that exposes a set of e-commerce/customer-support tools — backed by a real MySQL schema — over the Model Context Protocol. It has no LLM or agent logic of its own; it is a pure tool provider that any MCP client (in this repo, [`support-agent`](../support-agent/README.md)) can connect to and drive.

## What it does

`mcp-server` sits in front of a MySQL database of customers, products, orders, payments, refunds, and support tickets, and publishes 10 MCP tools an agent can call to work a support case end to end: look up a customer, pull their orders, check for a duplicate charge, verify a warranty window, review past tickets for repeat failures, issue a refund, and log the resolution.

Transport is **Streamable HTTP** (not stdio, not plain SSE), served by `spring-ai-starter-mcp-server-webmvc` at `http://localhost:8090/mcp`.

## Tech stack

- Java 25, Spring Boot 4.1.0, Spring AI 2.0.0
- Spring Data JPA + MySQL (schema owned by plain SQL, not Hibernate DDL)
- Maven (wrapper included — no local Maven install required)
- Docker Compose (auto-launched by `spring-boot-docker-compose` on `bootRun`)

## Architecture

```
dev.ilkin.ai.mcp.server
├── McpServerApplication      Spring Boot entry point
├── domain/                   JPA entities: Customer, CustomerOrder, OrderItem,
│                              Payment, Product, Refund, SupportTicket, Enums
├── repository/                Spring Data JPA repositories
├── dto/SupportDtos            Flat records returned by tools (no lazy-proxy leakage)
└── tool/
    ├── SupportQueryTools      Read-only tools (lookups, detection, checks)
    └── SupportActionTools     State-changing tools (refund, ticket logging)
```

`CustomerOrder` maps the `orders` table (named to avoid the SQL reserved word `ORDER`).

## Database schema

MySQL, database `mydatabase`, schema defined in [`db/init/01-schema.sql`](db/init/01-schema.sql), seeded by [`db/init/02-seed.sql`](db/init/02-seed.sql) (both run automatically against a fresh container by MySQL's `docker-entrypoint-initdb.d`):

| Table | Purpose |
|---|---|
| `customers` | name, email, phone, preferred language, loyalty tier (`STANDARD`/`SILVER`/`GOLD`/`PLATINUM`) |
| `products` | SKU, name, price, `specifications` JSON (voltage, dimensions, ...), warranty length, stock |
| `orders` | order number, customer, status, shipping address, total |
| `order_items` | line items per order |
| `payments` | one or more charges per order — an order with **more than one `CAPTURED`** payment is how a duplicate charge is detected |
| `refunds` | refund records, typed `GOODWILL` / `DUPLICATE_CHARGE` / `WARRANTY` / `RETURN` / `OTHER` |
| `support_tickets` | logged interactions: channel, raw message, detected language, intent, sentiment, resolution |

The seed data is purpose-built to exercise four demo scenarios: a customer's third cracked-jug complaint (goodwill refund), a pre-sales voltage question, a genuine duplicate charge on order `4471`, and a sarcastic bilingual multi-intent email. All seeded dates are relative to the current date, so the scenarios stay valid whenever you run it.

## MCP tools exposed

**Read-only** (`SupportQueryTools`):

| Tool | Description |
|---|---|
| `lookup_customer_by_email(email)` | Identify the sender: name, contact info, language, loyalty tier |
| `get_customer_orders(email)` | All orders for a customer, most recent first, with items and payments |
| `get_order_by_number(orderNumber)` | A single order by its human-facing number |
| `search_products(query)` | Fuzzy match on product name or SKU |
| `get_product_by_sku(sku)` | Full product details including the specifications JSON |
| `detect_duplicate_charges(orderNumber)` | Flags repeated `CAPTURED` charges against an order total |
| `check_warranty(orderNumber, sku?)` | In/out of warranty, based on order date + product warranty length |
| `get_customer_ticket_history(email)` | Past tickets, for spotting repeat failures |

**State-changing** (`SupportActionTools`):

| Tool | Description |
|---|---|
| `issue_refund(orderNumber, amount, refundType, reason, transactionRef?)` | Records a refund; if a `transactionRef` is given, marks that specific payment `REFUNDED` |
| `log_support_ticket(customerEmail, rawMessage, intent, sentiment, subject, detectedLanguage, resolution, orderNumber?, sku?)` | Records the interaction as a resolved ticket |

Tool schemas are generated from `@McpTool`/`@McpToolParam` annotations, so enum parameters (`RefundType`, `Intent`, `Sentiment`) advertise their exact allowed values to the connecting model.

## Configuration

[`src/main/resources/application.properties`](src/main/resources/application.properties):

| Property | Value | Meaning |
|---|---|---|
| `server.port` | `8090` | HTTP port |
| `spring.datasource.url` | `jdbc:mysql://localhost:33306/mydatabase` | Matches the compose port mapping below |
| `spring.datasource.username` / `password` | `myuser` / `secret` | App DB user |
| `spring.jpa.hibernate.ddl-auto` | `none` | Schema is owned entirely by `db/init/*.sql` |
| `spring.ai.mcp.server.protocol` | `streamable` | Streamable HTTP MCP transport |
| `spring.ai.mcp.server.name` | `support-agent-mcp-server` | MCP server identity |

No API keys are required to run this project on its own.

## Running it

Docker Compose starts automatically when the app boots (`spring.docker.compose.file` points at `mcp-server/compose.yaml`), so a plain `spring-boot:run` is enough:

```bash
cd mcp-server
./mvnw spring-boot:run          # macOS/Linux
mvnw.cmd spring-boot:run        # Windows
```

That brings up:

- **MySQL** on host port `33306` (container `support-agent-mysql`), seeded from `db/init/`
- The MCP server on `http://localhost:8090`, tools at `http://localhost:8090/mcp`

To manage the database independently instead:

```bash
docker compose -f mcp-server/compose.yaml up -d
```

### Verifying it's up

```bash
curl http://localhost:8090/mcp
```

Or connect any MCP-compatible client (Streamable HTTP) to `http://localhost:8090/mcp` — this is exactly what `support-agent` does.

## Notes

- The MySQL data directory is a named Docker volume (`mysql-data`); the seed scripts only run against a **fresh** volume. To reseed from scratch, remove the volume (`docker compose -f mcp-server/compose.yaml down -v`).
- Refunds and ticket logs are real writes — running the demo scenarios repeatedly against the same volume will accumulate refunds/tickets rather than resetting state.