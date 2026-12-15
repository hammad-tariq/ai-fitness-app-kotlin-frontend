"""Safe image validation and preprocessing (size-capped streaming read)."""

from __future__ import annotations

import io
import logging
import uuid
from pathlib import Path

from fastapi import HTTPException, UploadFile
from PIL import Image, UnidentifiedImageError

from app.config import Settings

logger = logging.getLogger(__name__)

_CHUNK = 64 * 1024


def detect_mime(header: bytes) -> str | None:
    if header.startswith(b"\xff\xd8\xff"):
        return "image/jpeg"
    if header.startswith(b"\x89PNG\r\n\x1a\n"):
        return "image/png"
    if header.startswith(b"RIFF") and b"WEBP" in header[:16]:
        return "image/webp"
    return None


async def _read_capped(file: UploadFile, max_bytes: int) -> bytes:
    chunks: list[bytes] = []
    total = 0
    while True:
        chunk = await file.read(_CHUNK)
        if not chunk:
            break
        total += len(chunk)
        if total > max_bytes:
            raise HTTPException(
                status_code=413,
                detail="File too large.",
            )
        chunks.append(chunk)
    return b"".join(chunks)


async def validate_and_load_image(file: UploadFile, settings: Settings) -> Image.Image:
    """Validate upload (extension, size, content) and return a PIL Image."""
    if not file.filename:
        raise HTTPException(status_code=400, detail="Missing filename.")

    # Path traversal protection
    safe_name = Path(file.filename).name
    suffix = Path(safe_name).suffix.lower()
    if suffix not in settings.allowed_extensions:
        raise HTTPException(
            status_code=400,
            detail=f"Unsupported file type '{suffix}'. Allowed: JPG, JPEG, PNG, WEBP.",
        )

    try:
        data = await _read_capped(file, settings.max_image_bytes)
    except HTTPException as exc:
        if exc.status_code == 413:
            raise HTTPException(
                status_code=413,
                detail=f"File too large. Max size is {settings.max_image_size_mb} MB.",
            ) from exc
        raise

    if not data:
        raise HTTPException(status_code=400, detail="Empty file.")

    mime = detect_mime(data[:32])
    if mime is None or mime not in settings.allowed_mime_types:
        raise HTTPException(
            status_code=400,
            detail="File content is not a valid JPG, PNG, or WEBP image.",
        )

    try:
        image = Image.open(io.BytesIO(data))
        image.load()  # Force decode to catch truncated/corrupt files
    except UnidentifiedImageError as exc:
        raise HTTPException(status_code=400, detail="Could not decode image.") from exc
    except OSError as exc:
        raise HTTPException(status_code=400, detail=f"Invalid image: {exc}") from exc

    if image.mode not in ("RGB", "RGBA", "L", "P"):
        image = image.convert("RGB")
    elif image.mode != "RGB":
        image = image.convert("RGB")

    return image


def save_temp_upload(data: bytes, settings: Settings, suffix: str = ".jpg") -> Path:
    settings.upload_dir.mkdir(parents=True, exist_ok=True)
    path = settings.upload_dir / f"{uuid.uuid4().hex}{suffix}"
    resolved = path.resolve()
    if not str(resolved).startswith(str(settings.upload_dir.resolve())):
        raise RuntimeError("Unsafe upload path detected.")
    resolved.write_bytes(data)
    return resolved


def cleanup_temp(path: Path | None, settings: Settings) -> None:
    if path is None or settings.keep_uploads:
        return
    try:
        if path.exists():
            path.unlink()
    except OSError as exc:
        logger.warning("Failed to cleanup temp file %s: %s", path, exc)
