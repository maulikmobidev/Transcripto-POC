---
name: android-gradle-version-compatibility
description: |
  Android Gradle dependency compatibility and stable version management skill for Android/KMP projects. Use this skill whenever adding libraries, configuring Gradle, upgrading AGP/Kotlin/Compose/Hilt/KSP, fixing dependency conflicts, resolving Gradle sync issues, or selecting stable compatible versions. Ensures all library versions are compatible with AGP, Kotlin, Compose Compiler, KSP, Hilt, Room, Navigation, and AndroidX libraries. Trigger on phrases like "dependency issue", "Gradle issue", "version compatibility", "stable version", "AGP issue", "Kotlin mismatch", "KSP issue", "Compose compiler issue", "library conflict", "dependency conflict", "plugin version", "Gradle sync failed", "incompatible Kotlin version", or "which version should I use".
---

# Android / KMP Dependency Compatibility & Stable Version Rules

## Principles

- Always prefer stable versions over alpha/beta/rc versions unless explicitly requested.
- Never randomly upgrade dependencies independently.
- Every dependency must be compatible with:
    - AGP version
    - Kotlin version
    - KSP version
    - Compose Compiler version
    - Gradle version
    - Java version
- Before suggesting a library version:
    - verify Kotlin compatibility
    - verify AGP compatibility
    - verify Compose Compiler compatibility
    - verify KSP compatibility
- Avoid mixing old AndroidX libraries with newest AGP/Kotlin versions.
- Avoid latest versions immediately after release unless proven stable.
- Prefer ecosystem compatibility over newest version.

---

# Mandatory Compatibility Check Order

Whenever adding or upgrading libraries, ALWAYS validate in this order:

```text
AGP
 ↓
Gradle
 ↓
Kotlin
 ↓
KSP
 ↓
Compose Compiler
 ↓
Compose Libraries
 ↓
Hilt / Room / Navigation
 ↓
Other AndroidX Libraries
```

Never skip this dependency chain.

---

# Required Questions Before Upgrading

If compatibility cannot be guaranteed, ALWAYS ask:

- Current AGP version?
- Current Kotlin version?
- Using KSP or KAPT?
- Compose enabled or not?
- Current Gradle version?
- Current Java version?
- Target SDK / compile SDK?
- Is project Android-only or KMP?

---

# AGP Compatibility Rules

## AGP is the source of truth

All major dependency versions must align with AGP.

---

## Example Stable Matrix

| AGP | Gradle | Kotlin | KSP | Java |
|---|---|---|---|---|
| 8.5.x | 8.7 | 2.0.x | matching Kotlin | 17 |
| 8.6.x | 8.8 | 2.1.x | matching Kotlin | 17 |
| 8.7.x | 8.9 | 2.1.x | matching Kotlin | 17 |
| 9.x | 9.x | 2.2.x | matching Kotlin | 17+ |

---

# Kotlin Compatibility Rules

## Kotlin controls:

- Compose Compiler
- KSP version
- Serialization
- Coroutines
- Hilt compiler
- Room compiler

Never upgrade Kotlin alone without checking:
- Compose Compiler support
- KSP compatibility
- AGP support

---

## KSP Rule

KSP version MUST match Kotlin version.

Example:

```text
Kotlin: 2.2.10
KSP: 2.2.10-2.0.2
```

Wrong combinations commonly cause:
- KSP crashes
- symbol processing failures
- generated code missing
- Room/Hilt compile failures

---

# Compose Compatibility Rules

## Compose depends on Kotlin compatibility

Never use arbitrary Compose Compiler versions.

Always verify:
- Compose Compiler supports current Kotlin version
- AGP supports Compose Compiler version

---

## Common Compose Errors

| Error | Cause |
|---|---|
| Compose Compiler incompatible | Wrong Kotlin version |
| This version requires Kotlin X | Kotlin mismatch |
| IR backend failed | Compose Compiler mismatch |
| Runtime crash after upgrade | Mixed Compose versions |

---

# Hilt Compatibility Rules

## Hilt depends on:
- Kotlin
- KSP/KAPT
- AGP

---

## Hilt Rules

- Prefer KSP over KAPT for new projects
- Hilt compiler version must match Hilt runtime
- Never mix old Hilt compiler with new Kotlin

---

## Common Hilt Errors

| Error | Cause |
|---|---|
| Cannot find generated class | KSP/KAPT issue |
| Hilt aggregation task failed | AGP mismatch |
| Dagger internal compiler error | Kotlin incompatibility |
| Missing binding | Incorrect module setup |

---

# Room Compatibility Rules

## Room depends on:
- Kotlin
- KSP/KAPT
- SQLite driver support

---

## Room Rules

- Prefer KSP
- Room compiler must match Room runtime version
- Avoid alpha Room versions in production

---

## Common Room Errors

| Error | Cause |
|---|---|
| Schema export issue | Wrong processor setup |
| Cannot access database impl | KSP failed |
| Generated implementation missing | Compiler mismatch |

---

# Navigation Compatibility Rules

## Navigation Compose must align with:
- Compose BOM
- Kotlin version
- AGP

Never mix:
- old navigation-compose
- new compose BOM

---

# Compose BOM Rules

## Prefer BOM instead of individual Compose versions

Preferred:

```kotlin
implementation(platform(libs.androidx.compose.bom))
```

Avoid:

```kotlin
implementation("androidx.compose.ui:ui:1.x.x")
implementation("androidx.compose.material3:material3:another-version")
```

Mixed Compose versions commonly cause:
- runtime crashes
- preview failures
- recomposition bugs

---

# Stable Version Selection Rules

## Always Prefer

| Type | Preferred |
|---|---|
| stable | ✅ |
| rc | only if necessary |
| beta | avoid |
| alpha | avoid in production |

---

# Dependency Upgrade Rules

## Safe Upgrade Order

```text
1. AGP
2. Gradle
3. Kotlin
4. KSP
5. Compose Compiler
6. Compose BOM
7. Hilt
8. Room
9. Navigation
10. Other libraries
```

Never upgrade everything simultaneously.

---

# When to Ask Before Changing Kotlin

ALWAYS ask before changing Kotlin version if project uses:

- Compose
- KSP
- Room
- Hilt
- Serialization
- KMP
- Realm
- SQLDelight

Because changing Kotlin can break:
- Compose Compiler
- generated code
- annotation processors
- Gradle plugins

---

# When to Ask Before Changing AGP

ALWAYS ask before changing AGP if project uses:

- old Gradle
- old Java
- old Compose
- KMP
- custom Gradle plugins
- React Native integration
- Flutter modules

Because AGP changes can break:
- build logic
- plugin APIs
- Compose compiler compatibility
- Gradle tasks

---

# Gradle Sync Failure Rules

When user shares Gradle errors:

## First identify category:

| Type | Examples |
|---|---|
| Kotlin mismatch | incompatible Kotlin |
| KSP mismatch | symbol processing failed |
| AGP mismatch | plugin requires newer AGP |
| Compose mismatch | Compose compiler issue |
| Java mismatch | Unsupported JVM target |
| Dependency conflict | duplicate classes |

---

## Never Guess Fixes

Before suggesting fixes:
- identify exact dependency versions
- identify AGP version
- identify Kotlin version
- identify plugin versions
- identify Java version

---

# Java Compatibility Rules

## Modern Android Preferred

| AGP | Java |
|---|---|
| 8.x | 17 |
| 9.x | 17+ |

Avoid Java 8 in modern Compose projects.

---

# Version Catalog Rules

Prefer centralized dependency management.

Use:
- `libs.versions.toml`

Avoid:
- hardcoded dependency versions everywhere

---

# Recommended Stable Android Stack (Reference)

## Modern Stable Stack Example

```text
AGP: 9.1.1
Gradle: 9.x
Kotlin: 2.2.10
KSP: 2.2.10-2.0.2
Compose BOM: latest stable compatible
Hilt: latest stable compatible
Room: latest stable compatible
Java: 17
```

---

# Troubleshooting Workflow

When user faces Gradle issues:

## Step 1
Collect:
- AGP version
- Kotlin version
- Gradle version
- Java version
- failing dependency
- full error

---

## Step 2
Check:
- Kotlin ↔ KSP
- Kotlin ↔ Compose Compiler
- AGP ↔ Gradle
- AGP ↔ Java

---

## Step 3
Only then suggest:
- version upgrades
- downgrades
- replacements

---

# Common Dependency Mistakes

| Mistake | Correct Approach |
|---|---|
| Upgrading Kotlin only | Verify ecosystem compatibility |
| Using latest alpha | Prefer stable |
| Random Compose versions | Use BOM |
| Wrong KSP version | Match Kotlin exactly |
| Mixing kapt + ksp unnecessarily | Prefer one processor system |
| Upgrading AGP blindly | Verify Gradle + Java support |
| Using outdated Java | Use Java 17 for modern Android |

---

# Best Practices

- Prefer stability over newest versions
- Upgrade dependencies incrementally
- Keep Kotlin + KSP aligned
- Keep Compose ecosystem version-aligned
- Use BOMs where possible
- Avoid alpha dependencies in production
- Verify compatibility before suggesting upgrades
- Always ask before major AGP/Kotlin upgrades
- Keep version catalog centralized
- Test clean rebuild after upgrades

---

# Mandatory AI Behavior Rules

When suggesting dependencies:

- NEVER suggest random latest versions blindly
- ALWAYS verify ecosystem compatibility
- ALWAYS check Kotlin compatibility
- ALWAYS check AGP compatibility
- ALWAYS ask before changing Kotlin/AGP if ecosystem may break
- ALWAYS prefer stable versions
- NEVER recommend alpha/beta unless user explicitly asks
- ALWAYS preserve existing working stack when possible
- ALWAYS minimize upgrade surface area

---

# Example Compatibility Flow

```text
User adds Hilt
    ↓
Check AGP version
    ↓
Check Kotlin version
    ↓
Select matching KSP version
    ↓
Select compatible Hilt version
    ↓
Verify Compose compatibility
    ↓
Suggest stable setup
```

Never skip compatibility validation.