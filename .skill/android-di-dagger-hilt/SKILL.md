---
name: android-di-dagger-hilt
description: |
  Dagger-Hilt dependency injection setup for Android/KMP - module definitions per layer, ViewModel injection with hiltViewModel(), repository bindings, constructor injection, and dependency provisioning using @Module/@Provides/@Binds.
---

# Android / KMP Dependency Injection (Dagger-Hilt)

## Principles

- One Hilt module per feature layer — create it only if there are dependencies to provide.
- Modules are discovered automatically by Hilt using annotations.
- Prefer constructor injection using `@Inject constructor()`.
- Use `@Binds` for interface-to-implementation mappings.
- Use `@Provides` only when constructor injection is not possible.
- In Compose root composables, always inject ViewModels via `hiltViewModel()`.

---

# Hilt Setup

## Application Class

Initialize Hilt in the Application class:

```kotlin
@HiltAndroidApp
class App : Application()
```

---

## AndroidManifest.xml

```xml
<application
    android:name=".App"
    android:allowBackup="true"
    android:icon="@mipmap/ic_launcher"
    android:label="@string/app_name" />
```

---

# Gradle Setup

## Root `libs.versions.toml`

```toml
[versions]
hilt = "2.57"
ksp = "2.2.10-2.0.2"

[libraries]
hilt-android = { module = "com.google.dagger:hilt-android", version.ref = "hilt" }
hilt-compiler = { module = "com.google.dagger:hilt-compiler", version.ref = "hilt" }
hilt-navigation-compose = { module = "androidx.hilt:hilt-navigation-compose", version = "1.3.0" }

[plugins]
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
```

---

## App `build.gradle.kts`

```kotlin
plugins {
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

dependencies {
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)
}
```

---

# Constructor Injection (Preferred)

Always prefer constructor injection whenever possible.

## Repository Example

```kotlin
class RoomNoteRepository @Inject constructor(
    private val dao: NoteDao
) : NoteRepository
```

## ViewModel Example

```kotlin
@HiltViewModel
class NoteListViewModel @Inject constructor(
    private val repository: NoteRepository
) : ViewModel()
```

---

# Module Definitions

Create modules only when:
- binding interfaces
- providing third-party dependencies

## Data Layer Module

Prefer `@Binds` for interface mappings.

```kotlin
@Module
@InstallIn(SingletonComponent::class)
abstract class NotesDataModule {

    @Binds
    @Singleton
    abstract fun bindNoteRepository(
        impl: RoomNoteRepository
    ): NoteRepository
}
```

## Core Data Module

Use `@Provides` when constructor injection is not possible.

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object CoreDataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(context, AppDatabase::class.java, "app.db").build()
    }
}
```

---

# Injecting in Android Components

Every Android component using injection must have `@AndroidEntryPoint`.

```kotlin
@AndroidEntryPoint
class MainActivity : ComponentActivity()
```

---

# Injecting in Composables

Always inject ViewModels in Root composables using `hiltViewModel()`.

```kotlin
@Composable
fun NoteListRoot(
    viewModel: NoteListViewModel = hiltViewModel()
) {
    // UI code
}
```

---

# Scoping Rules

| Scope | Annotation |
| :--- | :--- |
| Application | `@Singleton` |
| ViewModel | `@ViewModelScoped` |
