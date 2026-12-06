"""MCP stdio client. Connect only to servers you trust; tool calls require UI confirmation."""
import asyncio
import json
from pathlib import Path

from mcp import ClientSession, StdioServerParameters
from mcp.client.stdio import stdio_client

CONFIG_PATH = Path(__file__).resolve().parent.parent / "config" / "mcp_servers.json"

def load_servers():
    if not CONFIG_PATH.exists():
        return {}
    try:
        return json.loads(CONFIG_PATH.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError):
        return {}

def save_servers(data):
    CONFIG_PATH.parent.mkdir(parents=True, exist_ok=True)
    CONFIG_PATH.write_text(json.dumps(data, indent=2), encoding="utf-8")

async def _list_tools(server):
    params = StdioServerParameters(
        command=server["command"],
        args=server.get("args", []),
        env=server.get("env"),
    )
    async with stdio_client(params) as (read, write):
        async with ClientSession(read, write) as session:
            await session.initialize()
            result = await session.list_tools()
            return [{"name": t.name, "description": t.description or "", "inputSchema": t.inputSchema}
                    for t in result.tools]

async def _call_tool(server, name, arguments):
    params = StdioServerParameters(
        command=server["command"],
        args=server.get("args", []),
        env=server.get("env"),
    )
    async with stdio_client(params) as (read, write):
        async with ClientSession(read, write) as session:
            await session.initialize()
            return await session.call_tool(name, arguments)

def list_tools(server_name):
    server = load_servers().get(server_name)
    if not server:
        raise ValueError(f"Unknown MCP server: {server_name}")
    return asyncio.run(_list_tools(server))

def call_tool(server_name, tool_name, arguments):
    server = load_servers().get(server_name)
    if not server:
        raise ValueError(f"Unknown MCP server: {server_name}")
    return asyncio.run(_call_tool(server, tool_name, arguments))
