"""Text-to-Speech service using mlx-audio (Qwen3-TTS, Apple Silicon native)."""

import logging
import os
import tempfile

from mlx_audio.tts.generate import generate_audio

import config

log = logging.getLogger(__name__)


def synthesize(text: str, output_path: str | None = None) -> str:
    """Convert text to speech and save as WAV.

    Args:
        text: Text to synthesize (Korean/English supported).
        output_path: Optional output WAV path. Auto-generated if None.

    Returns:
        Path to the generated WAV file.
    """
    if output_path is None:
        fd, output_path = tempfile.mkstemp(suffix=".wav", dir=str(config.TEMP_DIR))
        os.close(fd)

    log.info("TTS synthesizing: %s", text[:80])

    generate_audio(
        text=text,
        model=config.TTS_MODEL,
        output_path=output_path,
        file_prefix="tts",
        audio_format="wav",
        verbose=False,
    )

    # generate_audio writes to output_path/tts_0.wav — find the actual file
    if os.path.isdir(output_path):
        # If output_path became a directory, find the wav inside
        for f in os.listdir(output_path):
            if f.endswith(".wav"):
                actual = os.path.join(output_path, f)
                log.info("TTS saved: %s", actual)
                return actual

    log.info("TTS saved: %s", output_path)
    return output_path
