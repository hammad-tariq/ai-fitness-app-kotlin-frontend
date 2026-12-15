"""AWS S3 upload/delete — streamed, size-capped, off the event loop."""

from __future__ import annotations

import asyncio
import logging
import re
import tempfile
import uuid
from dataclasses import dataclass
from functools import lru_cache
from pathlib import Path
from threading import Semaphore as ThreadSemaphore
from typing import BinaryIO

from fastapi import UploadFile

from app.config import Settings, get_settings

logger = logging.getLogger(__name__)

_SAFE_NAME = re.compile(r"[^a-zA-Z0-9._-]+")
_CHUNK = 64 * 1024
_upload_slots: ThreadSemaphore | None = None


@dataclass(frozen=True)
class UploadedMedia:
    url: str
    key: str
    content_type: str
    size_bytes: int


class S3ConfigError(RuntimeError):
    pass


class S3UploadError(RuntimeError):
    pass


def _get_upload_slots(settings: Settings) -> ThreadSemaphore:
    global _upload_slots
    if _upload_slots is None:
        _upload_slots = ThreadSemaphore(max(1, settings.s3_upload_concurrency))
    return _upload_slots


def _sanitize_filename(name: str) -> str:
    base = Path(name or "file").name
    cleaned = _SAFE_NAME.sub("_", base).strip("._") or "file"
    return cleaned[:120]


def _is_valid_image_header(header: bytes) -> bool:
    if header.startswith(b"\xff\xd8\xff"):
        return True
    if header.startswith(b"\x89PNG\r\n\x1a\n"):
        return True
    if header.startswith(b"RIFF") and b"WEBP" in header[:16]:
        return True
    return False


def _is_valid_video_header(header: bytes) -> bool:
    # ISO BMFF (MP4/MOV/M4V): ....ftyp
    if len(header) >= 8 and header[4:8] == b"ftyp":
        return True
    # WebM / Matroska EBML
    if header.startswith(b"\x1a\x45\xdf\xa3"):
        return True
    return False


def _detect_kind(filename: str, content_type: str | None, settings: Settings) -> str:
    suffix = Path(filename).suffix.lower()
    ctype = (content_type or "").split(";")[0].strip().lower()
    if suffix in settings.s3_image_extensions or ctype in settings.s3_image_mime_types:
        return "thumbnail"
    if suffix in settings.s3_video_extensions or ctype in settings.s3_video_mime_types:
        return "video"
    raise S3UploadError(
        f"Unsupported file type '{suffix or ctype}'. "
        f"Images: {', '.join(settings.s3_image_extensions)}; "
        f"Videos: {', '.join(settings.s3_video_extensions)}"
    )


def _resolve_content_type(suffix: str, ctype: str, kind: str) -> str:
    if ctype and ctype != "application/octet-stream":
        return ctype
    mapping = {
        ".jpg": "image/jpeg",
        ".jpeg": "image/jpeg",
        ".png": "image/png",
        ".webp": "image/webp",
        ".mp4": "video/mp4",
        ".mov": "video/quicktime",
        ".webm": "video/webm",
        ".m4v": "video/x-m4v",
    }
    return mapping.get(suffix, "image/jpeg" if kind == "thumbnail" else "video/mp4")


def _validate_meta(
    *,
    filename: str,
    content_type: str | None,
    header: bytes,
    size_bytes: int,
    kind: str,
    settings: Settings,
) -> str:
    if size_bytes <= 0:
        raise S3UploadError("Empty file.")

    suffix = Path(filename).suffix.lower()
    ctype = (content_type or "").split(";")[0].strip().lower()

    if kind == "thumbnail":
        max_bytes = settings.s3_max_thumbnail_bytes
        allowed_ext = settings.s3_image_extensions
        allowed_mime = settings.s3_image_mime_types
        if not _is_valid_image_header(header):
            raise S3UploadError("Thumbnail content is not a valid JPG/PNG/WEBP image.")
    elif kind == "video":
        max_bytes = settings.s3_max_video_bytes
        allowed_ext = settings.s3_video_extensions
        allowed_mime = settings.s3_video_mime_types
        if not _is_valid_video_header(header):
            raise S3UploadError(
                "Video content is not a valid MP4/MOV/WEBM/M4V (missing ftyp/EBML header)."
            )
    else:
        raise S3UploadError(f"Unknown media kind '{kind}'.")

    if size_bytes > max_bytes:
        mb = max_bytes / (1024 * 1024)
        raise S3UploadError(f"File too large. Max for {kind} is {mb:g} MB.")

    if suffix not in allowed_ext and ctype not in allowed_mime:
        raise S3UploadError(
            f"Invalid {kind} type '{suffix or ctype}'. Allowed: {', '.join(allowed_ext)}"
        )

    return _resolve_content_type(suffix, ctype, kind)


@lru_cache(maxsize=1)
def _cached_client_key(
    access_key: str, secret_key: str, region: str
) -> tuple[str, str, str]:
    return access_key, secret_key, region


def _s3_client(settings: Settings):
    try:
        import boto3
        from botocore.config import Config
    except ImportError as exc:
        raise S3ConfigError("boto3 is not installed. Run: pip install boto3") from exc

    _cached_client_key(
        settings.aws_access_key_id,
        settings.aws_secret_access_key,
        settings.aws_region,
    )
    return boto3.client(
        "s3",
        aws_access_key_id=settings.aws_access_key_id,
        aws_secret_access_key=settings.aws_secret_access_key,
        region_name=settings.aws_region,
        config=Config(
            retries={"max_attempts": 3, "mode": "standard"},
            max_pool_connections=max(4, settings.s3_upload_concurrency),
        ),
    )


def build_public_url(key: str, settings: Settings | None = None) -> str:
    settings = settings or get_settings()
    return f"{settings.s3_public_base}/{key.lstrip('/')}"


def key_from_public_url(url: str | None, settings: Settings | None = None) -> str | None:
    """Best-effort extract S3 object key from a stored public URL."""
    if not url:
        return None
    settings = settings or get_settings()
    base = settings.s3_public_base.rstrip("/") + "/"
    if url.startswith(base):
        return url[len(base) :].lstrip("/")
    # Virtual-hosted fallback
    marker = f"{settings.aws_bucket_name}.s3."
    if marker in url and ".amazonaws.com/" in url:
        return url.split(".amazonaws.com/", 1)[-1].lstrip("/")
    prefix = (settings.aws_s3_key_prefix or "workouts").strip().strip("/")
    idx = url.find(f"/{prefix}/")
    if idx >= 0:
        return url[idx + 1 :].lstrip("/")
    return None


def _require_s3(settings: Settings) -> None:
    if not settings.s3_configured:
        raise S3ConfigError(
            "S3 is not configured. Set AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY, "
            "AWS_REGION, and AWS_BUCKET_NAME in .env."
        )


def _put_fileobj_sync(
    *,
    body: BinaryIO,
    key: str,
    content_type: str,
    size_bytes: int,
    settings: Settings,
) -> None:
    from botocore.exceptions import BotoCoreError, ClientError

    slots = _get_upload_slots(settings)
    slots.acquire()
    try:
        client = _s3_client(settings)
        extra = {"ContentType": content_type}
        client.upload_fileobj(
            body,
            settings.aws_bucket_name,
            key,
            ExtraArgs=extra,
        )
    except (BotoCoreError, ClientError) as exc:
        # Log details server-side only; never leak bucket/endpoint info to clients.
        logger.exception("S3 upload failed")
        raise S3UploadError("S3 upload failed") from exc
    finally:
        slots.release()


def delete_keys(keys: list[str], settings: Settings | None = None) -> None:
    """Best-effort delete; logs and continues on failure."""
    settings = settings or get_settings()
    if not settings.s3_delete_orphans or not keys:
        return
    if not settings.s3_configured:
        logger.warning("Skipping S3 delete; S3 not configured (%d keys)", len(keys))
        return

    unique = [k for k in dict.fromkeys(k for k in keys if k)]
    if not unique:
        return

    from botocore.exceptions import BotoCoreError, ClientError

    client = _s3_client(settings)
    # delete_objects accepts up to 1000 keys
    for i in range(0, len(unique), 1000):
        batch = unique[i : i + 1000]
        try:
            client.delete_objects(
                Bucket=settings.aws_bucket_name,
                Delete={"Objects": [{"Key": k} for k in batch], "Quiet": True},
            )
            logger.info("Deleted %d S3 object(s)", len(batch))
        except (BotoCoreError, ClientError):
            logger.exception("S3 delete failed for batch of %d", len(batch))


async def delete_keys_async(keys: list[str], settings: Settings | None = None) -> None:
    await asyncio.to_thread(delete_keys, keys, settings)


async def _spool_upload(
    file: UploadFile,
    *,
    kind: str,
    folder: str | None,
    settings: Settings,
) -> UploadedMedia:
    _require_s3(settings)
    filename = file.filename or "upload.bin"
    resolved_kind = kind if kind in {"thumbnail", "video"} else _detect_kind(
        filename, file.content_type, settings
    )
    max_bytes = (
        settings.s3_max_thumbnail_bytes
        if resolved_kind == "thumbnail"
        else settings.s3_max_video_bytes
    )

    header = b""
    total = 0
    spool = tempfile.SpooledTemporaryFile(max_size=settings.s3_spool_max_memory_bytes)
    try:
        while True:
            chunk = await file.read(_CHUNK)
            if not chunk:
                break
            total += len(chunk)
            if total > max_bytes:
                raise S3UploadError(
                    f"File too large. Max for {resolved_kind} is "
                    f"{max_bytes / (1024 * 1024):g} MB."
                )
            if len(header) < 32:
                need = 32 - len(header)
                header += chunk[:need]
            spool.write(chunk)

        resolved_ctype = _validate_meta(
            filename=filename,
            content_type=file.content_type,
            header=header,
            size_bytes=total,
            kind=resolved_kind,
            settings=settings,
        )

        safe = _sanitize_filename(filename)
        prefix = (settings.aws_s3_key_prefix or "workouts").strip().strip("/")
        sub = (folder or resolved_kind).strip().strip("/")
        key = f"{prefix}/{sub}/{uuid.uuid4().hex}_{safe}"

        spool.seek(0)
        await asyncio.to_thread(
            _put_fileobj_sync,
            body=spool,
            key=key,
            content_type=resolved_ctype,
            size_bytes=total,
            settings=settings,
        )
    finally:
        try:
            spool.close()
        except Exception:  # noqa: BLE001
            pass

    url = build_public_url(key, settings)
    logger.info(
        "Uploaded %s to s3://%s/%s (%d bytes)",
        resolved_kind,
        settings.aws_bucket_name,
        key,
        total,
    )
    return UploadedMedia(
        url=url, key=key, content_type=resolved_ctype, size_bytes=total
    )


async def upload_file(
    file: UploadFile,
    *,
    kind: str,
    folder: str | None = None,
    settings: Settings | None = None,
) -> UploadedMedia:
    settings = settings or get_settings()
    return await _spool_upload(file, kind=kind, folder=folder, settings=settings)


# Back-compat for tests / callers that still pass bytes
def upload_bytes(
    *,
    data: bytes,
    filename: str,
    content_type: str | None,
    kind: str,
    folder: str | None = None,
    settings: Settings | None = None,
) -> UploadedMedia:
    settings = settings or get_settings()
    _require_s3(settings)
    resolved_kind = kind if kind in {"thumbnail", "video"} else _detect_kind(
        filename, content_type, settings
    )
    header = data[:32]
    resolved_ctype = _validate_meta(
        filename=filename,
        content_type=content_type,
        header=header,
        size_bytes=len(data),
        kind=resolved_kind,
        settings=settings,
    )
    safe = _sanitize_filename(filename)
    prefix = (settings.aws_s3_key_prefix or "workouts").strip().strip("/")
    sub = (folder or resolved_kind).strip().strip("/")
    key = f"{prefix}/{sub}/{uuid.uuid4().hex}_{safe}"

    import io

    body = io.BytesIO(data)
    _put_fileobj_sync(
        body=body,
        key=key,
        content_type=resolved_ctype,
        size_bytes=len(data),
        settings=settings,
    )
    return UploadedMedia(
        url=build_public_url(key, settings),
        key=key,
        content_type=resolved_ctype,
        size_bytes=len(data),
    )
