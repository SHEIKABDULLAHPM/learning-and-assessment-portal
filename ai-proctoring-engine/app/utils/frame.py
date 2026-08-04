"""
Frame utility helpers shared by REST routes and WebSocket handlers.
"""
import base64
import binascii
import concurrent.futures

import cv2
import numpy as np
import config

_DECODE_EXECUTOR = concurrent.futures.ThreadPoolExecutor(max_workers=2)


def decode_frame(data_url: str) -> np.ndarray:
    """Decode a base64 data-URL or plain base64 string to an OpenCV BGR frame.

    Parameters
    ----------
    data_url:
        Either a full ``data:image/...;base64,<data>`` URL or a raw
        base64-encoded JPEG/PNG string.

    Raises
    ------
    ValueError
        When the bytes cannot be decoded as an image or decoding exceeds
        the configured timeout.
    """
    if "," in data_url:
        data_url = data_url.split(",", 1)[1]

    if len(data_url) > config.MAX_FRAME_BASE64_CHARS:
        raise ValueError("Frame payload exceeds configured size limit")

    try:
        img_bytes = base64.b64decode(data_url, validate=False)
    except (ValueError, binascii.Error) as exc:
        raise ValueError("Invalid base64 image payload") from exc

    if len(img_bytes) > config.MAX_FRAME_BYTES:
        raise ValueError("Decoded frame exceeds configured size limit")

    nparr = np.frombuffer(img_bytes, np.uint8)

    try:
        future = _DECODE_EXECUTOR.submit(cv2.imdecode, nparr, cv2.IMREAD_COLOR)
        frame = future.result(timeout=config.DECODE_TIMEOUT_S)
    except concurrent.futures.TimeoutError:
        raise ValueError("Image decoding timed out — malformed or unsupported image data")

    if frame is None:
        raise ValueError("Could not decode image from provided data")

    return frame
