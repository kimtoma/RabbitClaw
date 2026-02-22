"""Speech-to-Text service using mlx-whisper (Apple Silicon optimized)."""

import logging
import mlx_whisper
import config

log = logging.getLogger(__name__)

_model_loaded = False


def _ensure_model():
    """Trigger model download on first call (lazy init)."""
    global _model_loaded
    if not _model_loaded:
        log.info("Loading whisper model: %s", config.WHISPER_MODEL)
        # Warm-up: transcribe silence to trigger download + compile
        mlx_whisper.transcribe(
            str(config.TEMP_DIR / "silence.wav"),
            path_or_hf_repo=config.WHISPER_MODEL,
            language="ko",
        )
        _model_loaded = True


def transcribe(audio_path: str, language: str | None = None) -> str:
    """Transcribe a WAV file to text.

    Args:
        audio_path: Path to WAV file (16kHz mono 16-bit recommended).
        language: ISO 639-1 code ("ko", "en", etc.) or None for auto-detect.

    Returns:
        Transcribed text string.
    """
    log.info("Transcribing: %s", audio_path)
    result = mlx_whisper.transcribe(
        audio_path,
        path_or_hf_repo=config.WHISPER_MODEL,
        language=language,
    )
    text = result["text"].strip()
    log.info("STT result: %s", text)
    return text
