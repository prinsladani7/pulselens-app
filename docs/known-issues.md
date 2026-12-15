# Known Issues & MVP Limitations

**Last Updated:** 2026-12-15T16:28:00Z  

---

## 1. Functional & Physiological Limitations

1. **Physical Device Validation Pending:** This repository was built and verified via JVM unit tests, synthetic signal tests, Robolectric Room tests, and Compose UI tests in a Windows build environment. Live optical fingertip validation on physical Android smartphones has **not yet been executed** (`NOT VERIFIED`).
2. **Not Clinically Validated:** No controlled human ECG comparison study has been performed. Do not make clinical accuracy claims or use for medical decisions.
3. **Motion Sensitivity:** Walking, talking, trembling hands, or pressing too firmly on the lens alters capillary blood flow and causes measurement rejection (`REJECTED_MOTION_ARTIFACT` / `REJECTED_ESTIMATOR_MISMATCH`).
4. **Peripheral Perfusion & Temperature:** Cold fingers, peripheral vasoconstriction, or nail polish/calluses on the illuminated fingertip pad reduce optical AC modulation amplitude and may trigger `"Signal too weak"`.
5. **Multi-Lens / Wide-Gap Rear Islands:** Some flagship phones with large camera islands have wide physical spacing between the primary rear lens and flash LED; users may need to shift their fingertip angle slightly to cover both.
6. **Hardware Torch Heating:** Flashlight heat varies by phone hardware. Sessions are capped at 20–30 seconds (45s hard torch watchdog), and consecutive measurements back-to-back are discouraged if the phone feels warm.

---

## 2. Current Build / Environment Notes

- No open build defects once Gradle verification runs cleanly (`AGENT_PROGRESS.md` tracks exact executed build/test outputs).
