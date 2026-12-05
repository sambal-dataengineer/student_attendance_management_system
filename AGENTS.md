# AGENTS.md: rules for AI coding agents

- PROJECT_SPEC.md is the source of truth. If code and spec disagree, stop and ask; do not guess.
- Work on ONE milestone at a time, only what the prompt asks for.
- Do not add any library, plugin or permission that is not in the spec's approved stack without asking first.
- Never commit secrets: keystores (*.jks, *.keystore), passwords, API keys, local.properties.
- Domain code (package `domain`) is pure Kotlin: no Android, Room or Firebase imports.
- Package name is com.sambal.attendancetracker. Never change it.
- Keep functions small, name things clearly, and add a short comment explaining WHY for any non-obvious logic.
- After every milestone: run ktlintCheck, detekt and unit tests, and report the results honestly, including failures.
- Prefer stable library versions. Do not use alpha or beta versions without asking.