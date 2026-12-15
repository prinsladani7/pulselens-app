# ADR-003: Dual Independent BPM Estimators with Cross-Check Gate

- **Status:** Accepted
- **Date:** 2026-12-15

## Context
A single FFT peak detector can mis-lock onto motion harmonics, while a single peak-interval detector can miscount dicrotic notches or baseline swings.

## Decision
Require both a Hann-windowed zero-padded FFT PSD estimator (`FrequencyDomainEstimator`) and an adaptive prominence refractory IBI estimator (`TimeDomainEstimator`) to succeed and agree within `max(8.0 BPM, 10%)` tolerance alongside `SQI >= Fair`.

## Consequences
- Positive: Prevents fabricated or erratic numbers from reaching the user when optical conditions degrade.
- Negative: Slightly higher rejection rate during motion or light pressure shifts, which is preferred over silent wrong BPMs.
