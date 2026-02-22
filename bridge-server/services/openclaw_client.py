"""OpenClaw gateway client — via SSH to openclaw user's CLI."""

import asyncio
import json
import logging
import shlex

import config

log = logging.getLogger(__name__)

OPENCLAW_BIN = "/Users/openclaw/.nvm/versions/node/v22.22.0/bin/openclaw"
CALLBACK_TIMEOUT = 120  # seconds


async def close():
    """No persistent connections to clean up."""
    pass


async def chat(message: str, image_url: str | None = None) -> str:
    """Send a message to OpenClaw via CLI and get a synchronous response.

    Args:
        message: User's text message (from STT or vision prompt).
        image_url: Optional (not yet supported via CLI).

    Returns:
        Assistant's text response.
    """
    # Build command as a list to avoid shell escaping issues
    cmd = [
        "ssh", "-o", "ConnectTimeout=5", "-o", "StrictHostKeyChecking=no",
        "openclaw@localhost",
        f"source ~/.zshrc; {OPENCLAW_BIN} agent --agent main --json --message {shlex.quote(message)}",
    ]

    log.info("OpenClaw → %s", message[:80])

    proc = await asyncio.create_subprocess_exec(
        *cmd,
        stdout=asyncio.subprocess.PIPE,
        stderr=asyncio.subprocess.PIPE,
    )

    try:
        stdout, stderr = await asyncio.wait_for(
            proc.communicate(), timeout=CALLBACK_TIMEOUT
        )
    except asyncio.TimeoutError:
        proc.kill()
        raise RuntimeError(f"OpenClaw CLI timed out after {CALLBACK_TIMEOUT}s")

    if proc.returncode != 0:
        err = stderr.decode().strip()
        raise RuntimeError(f"OpenClaw CLI error (exit {proc.returncode}): {err}")

    raw = stdout.decode().strip()

    try:
        data = json.loads(raw)
    except json.JSONDecodeError:
        log.warning("Non-JSON response: %s", raw[:200])
        return raw

    # Extract text from payloads
    payloads = data.get("result", {}).get("payloads", [])
    texts = [p.get("text", "") for p in payloads if p.get("text")]
    reply = "\n".join(texts) if texts else ""

    log.info("OpenClaw ← %s", reply[:80] if reply else "(empty)")
    return reply
