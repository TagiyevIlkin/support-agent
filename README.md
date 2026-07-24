# Spring AI MCP Support Agent Demo

This repository demonstrates a fully autonomous AI-powered customer support system built with **Spring AI** and the **Model Context Protocol (MCP)**.

The solution is split into two independent Spring Boot applications that work together:

| Project           | Description                                                                                                                                                                                                   |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| **mcp-server**    | Exposes customer support tools (customer lookup, orders, warranty checks, refunds, ticket logging, etc.) over the Model Context Protocol (MCP). It acts purely as a tool provider backed by a MySQL database. |
| **support-agent** | An autonomous email support agent that monitors a mailbox, uses an LLM together with the MCP tools to investigate customer requests, resolve cases, and send email replies automatically.                     |

## How They Work Together

```
Customer Email
      │
      ▼
support-agent
      │
      │ MCP Tool Calls
      ▼
mcp-server
      │
      ▼
   MySQL Database
```

The **support-agent** contains the AI agent and business workflow, while the **mcp-server** exposes the business capabilities as MCP tools. This separation allows the same MCP server to be reused by other AI agents or MCP-compatible clients.

## Projects

### support-agent

An autonomous Spring AI email support agent that:

* Monitors an inbox for new customer emails
* Uses an LLM with MCP tools to investigate requests
* Makes support decisions autonomously
* Sends threaded email replies
* Retries failed processing automatically

📖 See **`support-agent/README.md`** for complete documentation, architecture, configuration, and usage instructions.

---

### mcp-server

A Spring AI MCP server that:

* Connects to a MySQL customer support database
* Publishes customer support tools via MCP
* Provides order lookup, warranty checks, duplicate charge detection, refund creation, and ticket logging
* Can be used by any MCP-compatible AI agent

📖 See **`mcp-server/README.md`** for complete documentation, architecture, database schema, available tools, configuration, and setup instructions.

## Repository Structure

```
.
├── support-agent/
│   └── README.md
├── mcp-server/
│   └── README.md
└── README.md
```
