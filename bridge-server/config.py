"""Bridge Server configuration — loaded from .env + environment variables."""

import os
from pathlib import Path
from dotenv import load_dotenv

load_dotenv(Path(__file__).parent / ".env")

# ── Server ────────────────────────────────────────────────────────
HOST = os.getenv("BRIDGE_HOST", "0.0.0.0")
PORT = int(os.getenv("BRIDGE_PORT", "8420"))
AUTH_TOKEN = os.getenv("BRIDGE_AUTH_TOKEN", "")  # Bearer token for R1 ↔ Bridge

# ── OpenClaw ──────────────────────────────────────────────────────
OPENCLAW_URL = os.getenv("OPENCLAW_URL", "http://127.0.0.1:18797")
OPENCLAW_TOKEN = os.getenv("OPENCLAW_TOKEN", "")
OPENCLAW_SESSION_KEY = os.getenv("OPENCLAW_SESSION_KEY", "hook:rabbit:r1")
OPENCLAW_MODE = os.getenv("OPENCLAW_MODE", "webhook")  # "webhook" or "openai"

# ── STT (mlx-whisper) ────────────────────────────────────────────
WHISPER_MODEL = os.getenv("WHISPER_MODEL", "mlx-community/whisper-medium-mlx")

# ── TTS (mlx-audio / Qwen3-TTS) ──────────────────────────────────
TTS_MODEL = os.getenv("TTS_MODEL", "prince-canuma/Qwen3-TTS-0.6B-4bit")
TTS_SAMPLE_RATE = int(os.getenv("TTS_SAMPLE_RATE", "24000"))

# ── Paths ─────────────────────────────────────────────────────────
TEMP_DIR = Path(os.getenv("TEMP_DIR", "/tmp/rabbitclaw"))
TEMP_DIR.mkdir(parents=True, exist_ok=True)
