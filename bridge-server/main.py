"""RabbitClaw Bridge Server — Rabbit R1 ↔ OpenClaw gateway.

Endpoints:
    POST /voice  — WAV audio → STT → OpenClaw → TTS → WAV response
    POST /vision — Image + prompt → OpenClaw vision → TTS → WAV response
    GET  /health — Server status check
"""

import base64
import logging
import tempfile
import time
from contextlib import asynccontextmanager

from fastapi import FastAPI, File, Form, Header, HTTPException, Request, UploadFile
from fastapi.responses import FileResponse, JSONResponse

import config
from services import openclaw_client, stt_service, tts_service

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(name)s] %(levelname)s: %(message)s",
)
log = logging.getLogger("bridge")


# ── Auth helper ───────────────────────────────────────────────────


def verify_token(authorization: str | None):
    if not config.AUTH_TOKEN:
        return  # No auth configured
    if not authorization or not authorization.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="Missing Bearer token")
    if authorization[7:] != config.AUTH_TOKEN:
        raise HTTPException(status_code=403, detail="Invalid token")


# ── Lifespan ──────────────────────────────────────────────────────


@asynccontextmanager
async def lifespan(app: FastAPI):
    log.info("Bridge Server starting on %s:%d", config.HOST, config.PORT)
    log.info("OpenClaw mode: %s → %s", config.OPENCLAW_MODE, config.OPENCLAW_URL)
    yield
    await openclaw_client.close()
    log.info("Bridge Server stopped")


app = FastAPI(title="RabbitClaw Bridge", lifespan=lifespan)


@app.exception_handler(Exception)
async def global_exception_handler(request: Request, exc: Exception):
    log.exception("Unhandled error on %s %s", request.method, request.url.path)
    return JSONResponse(
        status_code=500,
        content={"error": type(exc).__name__, "detail": str(exc)},
    )


# ── POST /callback (OpenClaw async response) ─────────────────────


@app.post("/callback")
async def callback(request: Request):
    """Receive async response from OpenClaw webhook."""
    data = await request.json()
    run_id = data.get("runId", "")
    reply = data.get("reply", data.get("message", data.get("text", "")))
    log.info("Callback received: runId=%s reply=%s", run_id, reply[:80] if reply else "(empty)")
    if run_id:
        openclaw_client.resolve_callback(run_id, reply)
    return {"ok": True}


# ── GET /health ───────────────────────────────────────────────────


@app.get("/health")
async def health():
    return {
        "status": "ok",
        "openclaw_mode": config.OPENCLAW_MODE,
        "openclaw_url": config.OPENCLAW_URL,
    }


# ── POST /voice ───────────────────────────────────────────────────


@app.post("/voice")
async def voice(
    audio: UploadFile = File(...),
    language: str | None = Form(None),
    authorization: str | None = Header(None),
):
    """Process voice: WAV in → STT → OpenClaw → TTS → WAV out.

    The transcribed text is also returned in the X-Text-Response header
    and the assistant's reply in X-Assistant-Reply, so the R1 app can
    display text on screen while audio plays.
    """
    verify_token(authorization)
    t0 = time.monotonic()

    # 1. Save uploaded audio
    suffix = ".wav"
    with tempfile.NamedTemporaryFile(
        suffix=suffix, dir=str(config.TEMP_DIR), delete=False
    ) as f:
        content = await audio.read()
        f.write(content)
        audio_path = f.name
    log.info("Received audio: %d bytes → %s", len(content), audio_path)

    # 2. STT
    t1 = time.monotonic()
    user_text = stt_service.transcribe(audio_path, language=language)
    stt_ms = int((time.monotonic() - t1) * 1000)

    if not user_text:
        return JSONResponse(
            status_code=200,
            content={"error": "empty_transcription", "message": "No speech detected"},
        )

    # 3. OpenClaw
    t2 = time.monotonic()
    reply = await openclaw_client.chat(user_text)
    llm_ms = int((time.monotonic() - t2) * 1000)

    if not reply:
        return JSONResponse(
            status_code=200,
            content={"error": "empty_reply", "message": "OpenClaw returned no response"},
        )

    # 4. TTS
    t3 = time.monotonic()
    wav_path = tts_service.synthesize(reply)
    tts_ms = int((time.monotonic() - t3) * 1000)

    total_ms = int((time.monotonic() - t0) * 1000)
    log.info(
        "Pipeline: STT=%dms LLM=%dms TTS=%dms Total=%dms",
        stt_ms, llm_ms, tts_ms, total_ms,
    )

    return FileResponse(
        wav_path,
        media_type="audio/wav",
        headers={
            "X-Text-Response": user_text,
            "X-Assistant-Reply": reply,
            "X-Timing-STT-Ms": str(stt_ms),
            "X-Timing-LLM-Ms": str(llm_ms),
            "X-Timing-TTS-Ms": str(tts_ms),
            "X-Timing-Total-Ms": str(total_ms),
        },
    )


# ── POST /text (debug/test) ────────────────────────────────────────


@app.post("/text")
async def text_chat(
    message: str = Form(...),
    authorization: str | None = Header(None),
):
    """Debug endpoint: text → OpenClaw → text (no STT/TTS)."""
    verify_token(authorization)
    reply = await openclaw_client.chat(message)
    return {"user": message, "reply": reply}


# ── POST /vision ──────────────────────────────────────────────────


@app.post("/vision")
async def vision(
    image: UploadFile = File(...),
    prompt: str = Form("이 이미지에 무엇이 보이나요?"),
    authorization: str | None = Header(None),
):
    """Process vision: image + prompt → OpenClaw vision → TTS → WAV out."""
    verify_token(authorization)
    t0 = time.monotonic()

    # 1. Read image and encode as base64 data URL
    img_bytes = await image.read()
    content_type = image.content_type or "image/jpeg"
    b64 = base64.b64encode(img_bytes).decode()
    image_url = f"data:{content_type};base64,{b64}"
    log.info("Received image: %d bytes, prompt: %s", len(img_bytes), prompt[:60])

    # 2. OpenClaw (vision)
    t1 = time.monotonic()
    reply = await openclaw_client.chat(prompt, image_url=image_url)
    llm_ms = int((time.monotonic() - t1) * 1000)

    if not reply:
        return JSONResponse(
            status_code=200,
            content={"error": "empty_reply", "message": "OpenClaw returned no response"},
        )

    # 3. TTS
    t2 = time.monotonic()
    wav_path = tts_service.synthesize(reply)
    tts_ms = int((time.monotonic() - t2) * 1000)

    total_ms = int((time.monotonic() - t0) * 1000)
    log.info("Vision pipeline: LLM=%dms TTS=%dms Total=%dms", llm_ms, tts_ms, total_ms)

    return FileResponse(
        wav_path,
        media_type="audio/wav",
        headers={
            "X-Assistant-Reply": reply,
            "X-Timing-LLM-Ms": str(llm_ms),
            "X-Timing-TTS-Ms": str(tts_ms),
            "X-Timing-Total-Ms": str(total_ms),
        },
    )


# ── Entry point ───────────────────────────────────────────────────

if __name__ == "__main__":
    import uvicorn

    uvicorn.run("main:app", host=config.HOST, port=config.PORT, reload=True)
