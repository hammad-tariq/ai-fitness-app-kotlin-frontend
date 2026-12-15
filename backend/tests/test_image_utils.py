"""Image validation tests."""

import io

import pytest
from fastapi import HTTPException, UploadFile
from PIL import Image
from starlette.datastructures import Headers

from app.config import Settings
from app.services.image_utils import detect_mime, validate_and_load_image


def _upload(data: bytes, filename: str, content_type: str) -> UploadFile:
    return UploadFile(
        file=io.BytesIO(data),
        filename=filename,
        headers=Headers({"content-type": content_type}),
    )


@pytest.mark.asyncio
async def test_valid_png(tmp_path):
    buf = io.BytesIO()
    Image.new("RGB", (32, 32), color="green").save(buf, format="PNG")
    data = buf.getvalue()
    assert detect_mime(data[:32]) == "image/png"
    settings = Settings(upload_dir=tmp_path)
    img = await validate_and_load_image(
        _upload(data, "x.png", "image/png"), settings
    )
    assert img.size == (32, 32)
    assert img.mode == "RGB"


@pytest.mark.asyncio
async def test_path_traversal_filename_sanitized(tmp_path):
    buf = io.BytesIO()
    Image.new("RGB", (16, 16)).save(buf, format="JPEG")
    data = buf.getvalue()
    settings = Settings(upload_dir=tmp_path)
    # Path.name strips directories — should still validate as jpeg
    img = await validate_and_load_image(
        _upload(data, "../evil.jpg", "image/jpeg"), settings
    )
    assert img.mode == "RGB"


@pytest.mark.asyncio
async def test_reject_non_image(tmp_path):
    settings = Settings(upload_dir=tmp_path)
    with pytest.raises(HTTPException) as exc:
        await validate_and_load_image(
            _upload(b"hello", "a.jpg", "image/jpeg"), settings
        )
    assert exc.value.status_code == 400
