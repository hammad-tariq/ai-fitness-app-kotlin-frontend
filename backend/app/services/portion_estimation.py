"""Experimental portion / weight estimation (not used by default).

A standard Food-101 image classifier cannot reliably estimate food weight
from a single photograph. Any automatic portion module should live here,
isolated from classification and nutrition calculation.

Version 1 uses manual serving-size entry only.
"""

from __future__ import annotations

from dataclasses import dataclass


@dataclass
class PortionEstimate:
    estimated_grams: float | None
    method: str
    confidence: float | None
    disclaimer: str


def estimate_portion_from_image(*_args, **_kwargs) -> PortionEstimate:
    """Placeholder — returns no estimate.

    Do not claim classifier-based weight measurement.
    """
    return PortionEstimate(
        estimated_grams=None,
        method="manual_only",
        confidence=None,
        disclaimer=(
            "Automatic portion estimation is experimental and disabled. "
            "Enter serving weight in grams manually."
        ),
    )
