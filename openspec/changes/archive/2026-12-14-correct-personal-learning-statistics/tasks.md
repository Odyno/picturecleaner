# Tasks

## 1. Label provenance and migration

- [x] 1.1 Add `isReference` to `Label` and register the Room v2-to-v3 migration; add a migration regression test for legacy camera references, camera-path user decisions, and ordinary user labels, and verify those cases retain the intended provenance.
- [x] 1.2 Mark scan-created camera examples as references and user-created labels as decisions; update reference statistics to use provenance, and verify a camera image shared as junk is counted as a user decision.

## 2. Personal model statistics

- [x] 2.1 Pass user-decision class counts separately from the full training set; apply the activation threshold and `n / (n + 100)` weight only to user decisions while retaining reference examples for training, and add synthetic embedding tests for zero decisions, an underrepresented class, and reference-independent weight.

## 3. Document preference

- [x] 3.1 Default an unset document-classification preference to off without changing saved values; add focused tests for unset and explicitly enabled preferences and verify both outcomes.

## 4. Integration verification

- [x] 4.1 Run `./gradlew testDebugUnitTest assembleDebug` and verify the JVM tests pass and the debug APK builds with the Room migration registered.
