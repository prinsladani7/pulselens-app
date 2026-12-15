# Contributing to PulseLens

Thank you for contributing to PulseLens! Please keep these core engineering guardrails intact on every change:

1. **Never fabricate BPM readings:** Any signal that fails quality, stability, saturation, or dual-estimator agreement thresholds must reject cleanly with an informative guidance message and `null` BPM.
2. **Preserve DSP separation:** Keep `com.pulselens.heartratemonitor.signal` free of `android.*` imports so synthetic and deterministic JVM tests run fast without hardware.
3. **Preserve local-first privacy:** Never add `android.permission.INTERNET`, analytics SDKs, cloud backups (`android:allowBackup="false"`), or raw camera frame persistence.
4. **Keep non-medical framing:** PulseLens is strictly for educational and general wellness use. Never label readings "normal/abnormal" or claim clinical/ECG equivalence.
5. **Run all tests and Lint** before opening a pull request:
   - `./gradlew testDebugUnitTest`
   - `./gradlew lintDebug`
   - `./gradlew assembleDebug`
