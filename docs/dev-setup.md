# Developer setup

Recorded by T-001 on 2026-11-30 (macOS, arm64). Output tails are copied from the runs.

## Pinned versions (ADR-0003 point 2, ADR-0012 point 1)

| Item | Version | Why |
|---|---|---|
| Android Gradle Plugin | 9.5.3 | latest stable in `dl.google.com/dl/android/maven2` (no alpha, beta or rc) on 2026-11-30 |
| Kotlin | 2.4.21 | latest stable `kotlin-gradle-plugin` on Maven Central on 2026-11-30 (a patch of the 2.4.x line, no rc) |
| Gradle | 9.9.3 | current release from `services.gradle.org/versions/current`; wrapper pins the distribution sha256 |
| JUnit | 4.13.2 | latest 4.x; allow-list requires >= 4.13.1 |
| JDK | 21 (Temurin) | ADR-0003 toolchain; bytecode target 17 |

AGP 9 has built-in Kotlin, so `:app` applies only `com.android.application`. The catalog also declares `org.jetbrains.kotlin.android` and the root build loads it with `apply false`; that is what makes AGP use Kotlin 2.4.21 instead of its bundled 2.2.10 (checked with `./gradlew buildEnvironment`: `kotlin-gradle-plugin:2.2.10 -> 2.4.21`).

Advisory check (ADR-0012 point 1), OSV `POST https://api.osv.dev/v1/query` on 2026-11-30: `junit:junit` 4.13.2, `org.jetbrains.kotlin:kotlin-gradle-plugin` 2.4.21 and `com.android.tools.build:gradle` 9.5.3 each returned `{}` (no known vulnerability). Transitive artifacts were not checked.

SDK: `~/Library/Android/sdk` with platforms 34, 35, 36. Put its path in `local.properties` (gitignored):

```
sdk.dir=/Users/<you>/Library/Android/sdk
```

## Commands

```
$ export JAVA_HOME=$(/usr/libexec/java_home -v 21)
/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home
```

Wrapper, generated once from a downloaded 9.9.3 distribution (sha256 checked against `services.gradle.org`); the wrapper jar sha256 `621008af...3cdaf8` matches the published `gradle-9.9.3-wrapper.jar.sha256`:

```
$ gradle wrapper --gradle-version 9.9.3 --gradle-distribution-sha256-sum 4f2135b741f272acc88c168a52202a0a63fceee0cd61ee753da79694cd2b1e4b
BUILD SUCCESSFUL in 40s
1 actionable task: 1 executed
```

Build:

```
$ ./gradlew :app:assembleDebug
BUILD SUCCESSFUL in 55s
32 actionable tasks: 32 executed
```

Unit test (one test, `com.furgo.launcher.BootstrapTest`, 1 run, 0 failures, 0 skipped):

```
$ ./gradlew :app:testDebugUnitTest
BUILD SUCCESSFUL in 11s
23 actionable tasks: 6 executed, 1 from cache, 16 up-to-date
```

Dependency verification metadata (ADR-0012), generated against an empty `GRADLE_USER_HOME` after `clean`, with `--rerun-tasks` so that every task resolves its detached configurations. Without `--rerun-tasks` the file misses artifacts such as `aapt2`:

```
$ ./gradlew clean
$ ./gradlew --no-build-cache --rerun-tasks --write-verification-metadata sha256 :app:assembleDebug :app:testDebugUnitTest
BUILD SUCCESSFUL in 37s
39 actionable tasks: 39 executed
```

`aapt2` is published per operating system and Gradle records only the one it downloaded (`osx`). The `linux` and `windows` jars were added by hand to `gradle/verification-metadata.xml`; the linux sha256 equals the `.sha256` file published next to the jar on `dl.google.com`, the windows one was computed from the download. CI runs on Linux, so the linux entry matters.

Rerun with verification on, empty `GRADLE_USER_HOME`, after `clean`:

```
$ ./gradlew --no-build-cache :app:assembleDebug
BUILD SUCCESSFUL in 10s
$ ./gradlew --no-build-cache :app:testDebugUnitTest
BUILD SUCCESSFUL in 8s
$ ls app/build/outputs/apk/debug
app-debug.apk  913.8K
output-metadata.json  402B
```

## Manifest hygiene (T-004)

`ManifestHygieneTest` (`app/src/test/kotlin/com/furgo/launcher/hygiene/`) checks what ships, for every variant that `androidComponents.onVariants` reports:

- The merged manifest (`SingleArtifact.MERGED_MANIFEST`, text) is read for permissions and attributes.
- The variant's linked resources (`.ap_`, from `process<Variant>Resources`) are converted with `aapt2 convert --output-format proto`. A small protobuf wire reader in the test (no dependency) decodes `AndroidManifest.xml`, `resources.pb` and `res/xml/*.xml` into a DOM. Booleans are read from the compiled item, not from the source string. Malformed protobuf, duplicate attributes and unknown wire types fail closed (`XML_REJECTED`).
- The packaged manifest gets the same manifest checks as the merged text, so a flag added at link time (for example `--debug-mode`) is seen.
- The three referenced xml resources are resolved through `resources.pb` and must each have exactly one unqualified configuration of type file (no alias, no qualifier variants, no library or extra-directory copy). The decoded XML gets the network, data-extraction and backup rule checks. Namespace declarations other than android and tools are rejected.
- The platform reads only no-namespace attributes from the three rule files and reads a boolean only from its compiled item. So the checker reads attributes by namespace (`path` is not `android:path`), rejects any android-namespace attribute in them, treats a string-only boolean as not `false`, requires the exact root element (`network-security-config`, `data-extraction-rules`, `full-backup-content`, no namespace), and rejects an overlayable resource entry.
- Only APKs ship from this project (no `bundleRelease` or AAB is built). If a bundle is ever published, its link output must be checked too.
- A variant is checked as release unless its build type is named `debug`, whatever its `isDebuggable` flag says. Gradle passes `-Dhygiene.variant.<name>.release` (only `true` or `false` is accepted), `.manifest` and `.resources` per variant, plus `-Dhygiene.aapt2` and `-Dhygiene.moduleDir`. The `.ap_` path (`intermediates/linked_resources_binary_format/<variant>/process<Variant>Resources/`) is AGP-internal and tied to the AGP version; recheck it on every AGP upgrade.
- `aapt2` is AGP's own (`androidComponents.sdkComponents.aapt2`, the Maven artifact already in the verification metadata). If the property is absent, or the `.ap_` is missing, the test fails; it does not skip. No SDK build-tools are needed.
- A second, cheap layer scans `app/src/*/res/xml*` and `app/src/*/res/values*` (except `main/res/xml`, `test` and `androidTest`) for a file or an xml item with a referenced name.
- Source xml in fixtures is parsed with DOCTYPE, external entities and XInclude disabled.

Planted failures live in `app/src/test/resources/hygiene/<case>/` (the manifest is `merged-manifest.xml`, not `AndroidManifest.xml`, because CodeQL's `java/android/debuggable-attribute-enabled` query matches that file name); the `clean` case supplies the xml files that other cases do not override. `hygiene/proto/clean-debug.pb.ap_` and `clean-release.pb.ap_` are real output of AGP's Maven aapt2 (`aapt2-9.5.3-16666295-osx`, found under `~/.gradle/caches/<gradle>/transforms/*/transformed/`), made with `aapt2 convert --output-format proto -o <out> app/build/intermediates/linked_resources_binary_format/<variant>/process<Variant>Resources/linked-resources-binary-format-<variant>.ap_`; the tests plant structures on top of them with the writer in `ProtoBuilder.kt`. The `Test` tasks depend on each variant's `process<Variant>Resources` and take the manifests, linked resources and `src/*/res/xml*` and `values*` as inputs. The expected count is the number of `@Test` methods in `ManifestHygieneTest`; read it from `app/build/test-results/testDebugUnitTest/TEST-com.furgo.launcher.hygiene.ManifestHygieneTest.xml`.

```
$ ./gradlew --no-build-cache --rerun-tasks :app:testDebugUnitTest --tests '*ManifestHygiene*'
BUILD SUCCESSFUL
$ ./gradlew lint testDebugUnitTest assembleDebug
BUILD SUCCESSFUL
```

## Dependency denylist (T-005)

`./gradlew :app:checkDependencyDenylist` fails when a denied group:artifact (ADR-0012 point 4) is declared or resolved. `preBuild` depends on it, so `assembleDebug`, `assembleRelease`, `lint` and the unit tests fail too (a test reads this from the real task graph). The task is defined in `build-logic/dependency-denylist.gradle.kts` and applied to every subproject from a delimited T-005 block in the root `build.gradle.kts`, which also makes each project's `preBuild`, `check` and `assemble` depend on its own `checkDependencyDenylist` (today only `:app` exists). It reads the configurations at execution time, so configurations that AGP creates late are included. It checks:

- every dependency and dependency constraint declared on any configuration (so an `exclude`, `isTransitive = false`, a substitution or a BOM-supplied version cannot hide it);
- the resolved graph of every resolvable configuration: each component, each requested selector (so a substitution that replaces a denied request still fails) and each capability a component provides. This covers compile, runtime, test and androidTest of every variant, AGP and Kotlin tool classpaths, and the buildscript (plugin) classpaths of `:app` and the root project;
- on every configuration except the exempt set `androidApis` and `androidJdkImage` (AGP 9.5.3 creates both, resolvable, with an SDK file dependency: `android.jar` and the JDK image): any `files()`, `fileTree()` or flat-directory dependency (including ones inherited through `extendsFrom`), and any resolved artifact that is neither a module nor a project artifact. That includes `coreLibraryDesugaring` and `lintChecks`, whose contents ship in or run against the APK. The exemption applies only to project configurations (never buildscript or settings ones), and every file in an exempt configuration must lie under `<sdk>/platforms/` of the one SDK directory AGP uses (first of `sdk.dir` in `local.properties`, `ANDROID_HOME`, `ANDROID_SDK_ROOT`; not their union; AGP 9.5.3 reads the same three, and also the `android.home` system property, which the script does not trust, so that one fails closed; a relative path is taken from the root project directory, as AGP does), else the task fails. `<sdk>/extras/` (Play services, Google Repository on CI images) is not trusted. No JDK path is trusted; the nested test builds write a fake SDK with `platforms/` into `local.properties`, and `-Ddenylist.trustJavaHome=true` has no effect. In this repository the files are `platforms/android-36/android.jar` and `core-for-system-modules.jar`. The set is in `exemptConfigurations` in the script; there is no other allow mechanism;
- repositories: a `flatDir` repository in `pluginManagement`, `dependencyResolutionManagement`, the settings `buildscript`, the project, the project `buildscript` or the root `buildscript` fails; a local-file repository (maven, ivy, `mavenLocal()`) fails in the project and the two `buildscript` repository lists: the `url`, every maven `artifactUrls` entry, and every ivy `artifactPattern`/`ivyPattern` (a pattern with no scheme, a `file:` scheme or a drive letter counts as local; Gradle turns plain paths into `file:` URIs). Ivy patterns are read from Gradle's internal repository descriptor (no public getter), so a Gradle upgrade must re-verify `fileLocationsInIvyPatternsAndMavenArtifactUrlsFail`. Settings repositories may use `file:` URLs. Not checked: the URL of non-`UrlArtifactRepository` kinds;
- the settings: the `buildscript` classpath of `settings.gradle.kts` is checked like the project ones. `settings.gradle.kts` publishes itself as `gradle.extra["dependencyDenylistSettings"]`; without that line the task fails.

The list is `build-logic/dependency-denylist.txt`, the only place to edit: one `group` (matches that group and subgroups) or `group:artifact` (trailing `*` allowed) per line, case-insensitive. Each line must match `^[A-Za-z0-9_.-]+(:[A-Za-z0-9_.-]+\*?)?$` after trimming spaces and tabs, the group must not start or end with a dot or contain `..`; a BOM, non-ASCII character, inline comment or wildcard in the group fails the build. A missing file, no entries or a malformed line also fails it.

What the gate cannot see (human review still needed):

- Gradle plugin bytecode: a plugin can add code or dependencies at build time that never appear as a declared or resolved dependency. Only the plugin's own coordinates and its declared dependencies are checked.
- Source or vendored code copied into the repository, a jar renamed or added outside Gradle, and code downloaded at run time.
- A denied artifact that is excluded: it is then on no classpath, so the exclude is the remedy. A declared denied dependency fails even if it carries an exclude.
- New SDKs whose group is not in the list: the list needs a human to extend it. Entries for groups that could not be confirmed on Maven Central or Google Maven are kept on purpose. Checked 2026-12-02 against repo1.maven.org: `com.umeng`, `com.tencent.bugly`, `cn.jiguang`, `com.baidu.mobstat`, `com.getui`, `com.mapbox.mapboxsdk:mapbox-android-telemetry` and `com.mapbox.common` (only `logger` there; the rest is on Mapbox's own repository) exist. Not found on Central or Google Maven (vendor-hosted ids, kept): `com.huawei.agconnect`, `com.appsee`, `org.matomo.sdk`, `org.piwik.sdk`, `com.fullstory`, `com.logrocket`, `com.localytics`, `sdk.pendo.io`, `com.singular.sdk`, `io.airbridge`, `com.pangle.global`, `com.bytedance.sdk`, `com.mbridge.msdk`, `com.tapjoy`.
- `buildSrc` and `includeBuild` builds: their classpaths are not covered unless the same script is applied there.
- Any flatDir or `file:` repository path that is not reached by the lists above (for example a `file:` URL in a settings repository, or a repository added by an init script); what such a repository serves has no checkable coordinates.
- The `Settings` object is passed as `gradle.extra["dependencyDenylistSettings"]` and cast by the script; a different object, or removing the line, fails the task, but a wrong-but-valid `Settings` would be trusted.
- The CI by-name check of the guard task greps the hard-coded `:app:` task line; extend it when a module is added (every subproject now has its own `checkDependencyDenylist`).
- Init scripts, and the `plugins {}` block of `settings.gradle.kts` beyond what lands on the settings buildscript classpath. Plugin classpaths resolved by `pluginManagement` for project `plugins {}` blocks are covered through each project's and the root buildscript classpath.
- `-x checkDependencyDenylist` on a developer machine: only CI blocks it, and adding that step to `ci.yml` is a human task.

The task resolves configurations at execution time, so it is marked `notCompatibleWithConfigurationCache`; the project does not use the configuration cache.

The wiring test also reads the task state when the task graph is ready (`denylistTaskState`): it must be enabled, have no `onlyIf`, have actions, be in the task graph (so `-x checkDependencyDenylist` fails the test run), and read the canonical `build-logic/dependency-denylist.txt`.

`DependencyDenylistTest` (`app/src/test/kotlin/com/furgo/launcher/denylist/`) starts Gradle from the running distribution as a process, with no TestKit. It runs two nested builds over generated projects with a local file repository of generated POMs and one Gradle module file, applying the real script and the real denylist (or a per-project list). The nested build gets only `JAVA_HOME` and the variables named here, and an isolated `--gradle-user-home` under `app/build/tmp/denylist`; it passes `PATH`, `SystemRoot` and `USERPROFILE` through and points `TEMP`/`TMP` at the scratch folder, kills the whole process tree on its 10-minute timeout, uses `gradle.bat` on Windows (not run on Windows here) and the test fails with a clear message when Gradle's home directory is unknown. Read the count from `app/build/test-results/testDebugUnitTest/TEST-com.furgo.launcher.denylist.DependencyDenylistTest.xml`.

```
$ ./gradlew :app:checkDependencyDenylist
BUILD SUCCESSFUL
$ ./gradlew --no-build-cache --rerun-tasks :app:testDebugUnitTest --tests '*DependencyDenylist*'
BUILD SUCCESSFUL   (41 tests, 0 failures, 0 skipped)
```

## Updating dependencies

Follow ADR-0012 point 1: check the exact version against OSV or the GitHub advisory database, then regenerate the metadata with the command above (empty `GRADLE_USER_HOME`, `clean`, `--rerun-tasks`) and keep the linux and windows `aapt2` entries in step with the AGP version. A human reviews every change to `gradle/verification-metadata.xml`.

## Harness-free release (T-006)

`./gradlew :app:checkReleaseHarnessFree` fails when test harness reaches a release build (REQ-ENG-014). It covers every variant whose build type is not `debug`, whatever its `isDebuggable` flag says. It is a `Test` task that runs `ReleaseHarnessFreeTest` and `HarnessWiringTest` (`app/src/test/kotlin/com/furgo/launcher/harness/`) on the real artifacts; the code is in `ReleaseHarnessScanner.kt` and `RuleSet.kt`. `assemble<Variant>`, `package<Variant>` and `bundle<Variant>` are finalized by it, `check` depends on it, and it depends on `assemble<Variant>`. Block in `app/build.gradle.kts`: `BEGIN T-006` to `END T-006`.

Rules are data: `build-logic/harness-rules.txt` holds the word lists, the test-library lists and the `allow` list. Format `kind value`, one entry per line, ASCII only; a missing file, a missing required kind, an unknown kind, a malformed or duplicate line fails the build. A change to this file is a human-reviewed change (it is the escape hatch). Gradle passes its path as `-Dharness.rules` to every `Test` task and declares it as an input.

What it reads, per release-like variant:

- The built APK (`SingleArtifact.APK`; only `.apk`, `output-metadata.json` and `baselineProfiles/` may be in the directory). Each zip entry is read with a hard cap (64 MB per entry, 256 MB total) whatever the entry header says, the task runs with a 1 GB heap, and running out of memory is a rejected scan, not a pass; duplicate or unsafe names fail. Every `classes*.dex` and every entry that starts with the dex magic is parsed (header, adler32, SHA-1; strict UTF-8; no dependency) and all type descriptors are checked. A `.class` file or a nested archive fails, because it is not inspected.
- The packaged binary `AndroidManifest.xml` (own reader, all reads bounds-checked; attributes are found by resource id, `android:name` must have id 0x01010003 in the android namespace and the raw string index must equal the typed data) and the merged manifest (namespace-aware DOM). Checked: components (`activity`, `activity-alias`, `service`, `receiver`, `provider`), the `<application android:name>` class, `<uses-library android:name="android.test.*">` and `<instrumentation>`. A component declared only in a source set whose name has the word `debug` or `test` (`src/<set>/AndroidManifest.xml`; words, so `latest` and `contest` are ordinary sets) fails. The two manifests must declare the same components, and their package must equal the variant's application id.
- First-party resource and asset names: every file under `src/<set>/res` and `src/<set>/assets` of a set that can ship, plus the entry names in the APK outside `res/` (assets, `META-INF`, dex-suffixed and root names).
- `resources.arsc` resource keys, for library markers only. The table has no origin (library and first-party keys are mixed: `abc_vector_test` from AppCompat must not fail), so the word rule is not applied to it. AGP 9.5.3 also shortens `res/` entry names in release builds, so those names are not word-checked either; only the arsc keys and the source files are seen.
- The resolved release runtime classpath (`variant.runtimeConfiguration`): components, variants, capabilities, artifact file names and declared dependencies, including requested capabilities. Fails on a `-test-fixtures` capability or variant, on a test or mock library (group list in the rules file), on a harness word in the artifact name or in any project path segment (`:test-support`, `:benchmark`, `:tools:fault-plugin`), and on a project named like the fault plugin. The classpath goes to the test as a file written by `writeHarnessFacts`.
- If the variant is minified: the R8 mapping file's original class names are checked, and the variant fails if the mapping file is missing (see R8 below).
- The wiring (see below).

A nested `Stub` (and `Stub$Proxy`) is not the word `stub` only when its outer class has a `.aidl` file in `src/<set>/aidl` (AIDL generates `IFoo$Stub` and `IFoo$Stub$Proxy`, ADR-0001, ADR-0010); `FakeStub`, `IFoo$FakeStub` and a `$Stub` without an `.aidl` file still fail. The prefix list is checked against the first word of the class name and of every nested name (`Elm$Fakereply`, `Obd$Mocker`), so classes such as `Testimonial`, `Mockingbird`, `SpeedTestWidget`, `TestDriveMode`, `MockupPreview`, `StubbornRetry` and `EmulatorDetector` are flagged; that is the heuristic, and the reviewed escape hatch is an `allow` line (a test pins that these names are flagged and can be allowed). Known limits: a harness word embedded in the middle of one token (`Xfakeelm`) is not matched, and ordinary phrases such as "test again" (REQ-NAV-021) are flagged by the word rule. `runtime-package` entries must not cover `com.furgo`, and `allow` wildcards need at least four package segments before the `*`. Because `androidx.*` and similar packages are exempt from the word rule, first-party code is checked on its own, from three sides: every `src/<set>/kotlin|java` file must declare a package under `com.furgo.` (comments are stripped first, Kotlin comments nest and Java comments do not, so a commented decoy `package` cannot hide the real one); a source that mentions `JvmPackageName`, `INVISIBLE_REFERENCE` or `INVISIBLE_MEMBER` fails; and every `.class` file in the module's own compile output (`coreguard.variant.<name>.classes`) must sit under `com/furgo/`.

Name rules are heuristics (REQ-ENG-014 names components, not word lists). A name is split into words at camel case, digits and separators (`Fake2Elm` is fake, 2, elm); a single word from the `word` list fails; a `phrase` fails only as consecutive words (`fault+plugin` matches `FaultPlugin` and `fault_plugin`, never `DefaultPluginRegistry`; `key+recorder` matches `KeyRecorder`, never `HotkeyRecorder`); a lower-case package segment that starts with a `prefix` word (`testutil`, `fakes`, `emulatorbridge`) fails. They are applied to every class that is not in a `runtime-package` (kotlin, androidx, android, java, ...); libraries are identified by package and are checked by the library list only. Domain names that contain a harness word (`TestConnectionAction`, `SelfTestScreen`, `WiringHarnessInfo`) are flagged on purpose; review them, rename them or add the exact name (or a prefix ending in `*`) as an `allow` line. Simulated, demo and replay sources are not matched (REQ-VEH-015, REQ-PLUG-231, REQ-PLUG-232). The runtime dependencies in the ADR-0012 allow-list (coroutines core and android, serialization-json, core, annotation, profileinstaller) match none of the rules.

Wiring: `writeHarnessFacts` reads the real task graph (dependsOn and finalizedBy) when the graph is ready. `HarnessWiringTest` asserts that `assemble<Variant>`, `package<Variant>`, `bundle<Variant>` and `check` reach `checkReleaseHarnessFree`, that the task is enabled, has only Gradle's built-in `onlyIf` and one action, has the class `Test_Decorated`, has no `ignoreFailures`, no test-filter excludes, exactly the two expected include patterns, configured test class directories and a 1 GB heap. `verifyHarnessResults`, the finalizer that reads the result files, is pinned the same way (finalizer of the check, enabled, built-in `onlyIf`, one action, plain task class). The check's own result directory is deleted by `writeHarnessFacts` before every run, so a result file from an earlier run cannot exist. `verifyHarnessResults` then fails unless the check executed, or was legitimately UP-TO-DATE or FROM-CACHE (a disabled check or one with `onlyIf { false }` is `SKIPPED` and fails), and the result XML shows at least 2 `ReleaseHarnessFreeTest` tests and 1 `HarnessWiringTest` test with no failure, error or skip. `writeHarnessFacts` always runs and every release `assemble`, `package` and `bundle` task depends on it, as do the unit-test tasks. It fails, from the live task graph (not from a cached string), when a release build task is scheduled and `checkReleaseHarnessFree` is not, so `-x checkReleaseHarnessFree` and abbreviations such as `-x cRHF` fail the build. The wiring file that the unit-test tasks take as an input holds no per-invocation graph facts, so it does not invalidate their cache. The expected class names of the `onlyIf` spec and the action are Gradle-internal (9.9.3): recheck them on every Gradle upgrade. Blocking `-x verifyHarnessResults` or a filtered `--tests` run for a release-only job is a CI concern (T-252).

Unit-test tasks and the test classpath are found per variant (`HasUnitTest`), not by the name `testDebugUnitTest`.

R8: enabling minify blinds the name rules on the dex (classes are renamed and inlined; the logic still ships). The check therefore reads `SingleArtifact.OBFUSCATION_MAPPING_FILE` for a minified variant, checks the original class names in it, and fails when the variant is minified and has no mapping file. Planted check: minify on with a `FakeElm327` class fails with `original class ... has harness word`. Until the app has components, R8 removes every unused class: a minified build then needs a kept class (`-keep,allowobfuscation class com.furgo.** { *; }`), otherwise the scan fails closed with `no dex file was scanned`. The mapping file is parsed strictly (an unparseable non-comment line, or a non-ASCII first-party class name, rejects the scan). The commit that turns R8 on must keep this; it is not a substitute for reviewing what R8 inlines. Library, manifest and classpath rules are unaffected.

The three wiring strings of the build (T-005 `denylistWiring`, T-007 `apkSizeWiring`, T-006 `harnessWiring`) walk `assemble<Variant>`'s task dependencies. Done at execution time, that walk throws `Cannot convert .../outputs/apk/release to a task` once the `SingleArtifact.APK` provider has been read in the same build; whether it fails depends on task order and warm or clean state (bisected: removing `inputs.dir(apkDir)` made it pass; the Gradle-internal cause was not isolated). Fix: each string is computed once in `gradle.taskGraph.whenReady`, before any task runs, and cached (`lazy`); the properties return the cached value. `./gradlew check` and `./gradlew build` were run five times in a row, clean and warm, in different task orders (see the T-006 report). T-005's and T-007's hooks are limited to `test.+UnitTest` tasks (a wider match also applied them to `checkReleaseHarnessFree`). T-007's own assertion that `check` reaches its size task is still direct: T-007 adds `check` -> `check<Variant>ApkSize` itself, so it does not depend on the harness check path.

Fail closed: a malformed dex, manifest, resource table or rule file, a missing manifest, property or APK, an empty variant list or classpath, and a scan with no dex, no first-party class (or mapping class), no resource name or no source file all fail the task. Declared Gradle inputs: APK directory, merged manifest, resolved classpath facts, wiring, namespace, application id, minify state, mapping file, rule file, `src/*/AndroidManifest.xml`, `src/*/res/**`, `src/*/assets/**` and the test classes.

Not covered (human review or other checks):

- Debug-only detection reads `src/<set>/AndroidManifest.xml` of sets named with the word `debug` or `test`; a manifest re-pointed with `sourceSets.<name>.manifest.srcFile(...)` from another directory is not seen as debug-only (the name rules, `<instrumentation>` and library rules still apply; no public AGP API for the variant's manifest sources was found).
- `testOnly` and `debuggable` flags in a release manifest are not checked here; T-004 covers the manifest flags.
- `-x checkReleaseHarnessFree` and `--tests` filters on a developer machine or in a job are CI concerns (T-252 wires the task and must not filter tests).
- Gradle plugin bytecode, strings inside dex, content of binary resources other than names and keys, resource keys inside `values` files of the first-party sources, AAB bundles (no bundle is built; `bundle<Variant>` is wired to the check anyway), and libraries that are not on the test-library list.
- The `runtime-package` exemption means a harness class placed in `kotlin.*`, `androidx.*` or similar packages is not caught by the word rule.

```
$ ./gradlew --no-build-cache --rerun-tasks :app:checkReleaseHarnessFree
BUILD SUCCESSFUL   (ReleaseHarnessFreeTest 2 tests, HarnessWiringTest 1 test, 0 failures, 0 skipped)
$ ./gradlew --no-build-cache lint testDebugUnitTest assembleDebug assembleRelease
BUILD SUCCESSFUL   (HarnessScannerTest, HarnessRulesTest, HarnessWiringTest and every earlier suite: 0 failures, 0 skipped)
```

Mutation checks run on 2026-12-01, each reverted afterwards. Real build (the task or the wiring test fails): `implementation("junit:junit:4.13.2")`; a `staging` build type with `stagingImplementation` junit; a `FakeElm327` class in `src/main`; an `<instrumentation>` element; a `FaultPluginService` component; a debug-only activity wired into the release source set; `assets/fixtures/obd.txt`; `src/main/res/raw/fake_obd.txt`; temporary `:probe-fixtures` as `testFixtures(project(...))`, `:fault-plugin` and `:test-support` modules; R8 on with a `FakeElm327` class; no finalizer on `bundle<Variant>`; `check` without the dependency; `onlyIf { true }`, an extra `doLast`, `enabled = false` and `-x checkReleaseHarnessFree` on the check task; an empty `word` section, a malformed line and a missing rule file. Must pass: `DefaultPluginRegistry`, `HotkeyRecorder` and `res/drawable/default_plugin_icon.xml` in `src/main`; a clean `staging` variant with an application id suffix; a minified clean build. Editing the rule file reruns the task (not served from cache). Checker mutations (`HarnessScannerTest`, `HarnessRulesTest` fail): phrases as joined substrings, no digit split, no package-prefix rule, no allowlist, substring source-set names, rule file accepting an empty or non-ASCII file, word rule on arsc keys, on `res/` entries, no `META-INF` names, no project-segment check, no artifact-name check, no raw/typed attribute check, lenient UTF-8, no zip read cap, a broken mapping-file regex.

## Core package import guard (T-003)

`CorePackageRuleTest` fails when `core.*` references anything but `java`, `javax`, `kotlin`, `kotlinx`, the `org.jetbrains.annotations` that Kotlin writes into class files, and `core` itself. ADR-0003 point 7 (amended 2026-12-02, issue #293) is the reference for the rule; the guard enforces it. The KDoc of `CorePackageRule` (`app/src/test/kotlin/com/furgo/launcher/arch/`) describes the mechanics and known gaps, and this section lists how the build feeds it.

- Allowed roots are trusted by origin, not by package name. A class that the module compiles outside core is first-party whatever its package (a `kotlinx.zz.Bridge` in `src/main` fails). A `javax`/`kotlin`/`kotlinx`/annotations class that core references must be a JDK runtime class or come from `kotlin-stdlib`; any other jar class is scanned for platform references and what it references is followed; a class found nowhere, or in a jar that holds `android.os.Build`, fails. `android`, `androidx`, `dalvik`, `com.android`, `org.json`, `org.xmlpull`, `org.apache.http`, `javax.microedition` and `kotlinx.coroutines.android` are denied by name everywhere (the real `kotlinx-coroutines-android` is allow-listed by ADR-0012 for app code, and is never allowed in `core`). Core test classes (the test task's class directories) may also use JUnit and Hamcrest.
- Sources: `src/main/kotlin`, `src/main/java`, every other source set except `test*` and `androidTest*`, and every Kotlin or Java directory a variant compiles (`variant.sources`, so a custom `srcDir` is scanned). The test fails if a declared source file was not read. Core sources outside `src/main` are a violation. The `package` line and the imports are found with linear tokenisers, not regexes (a file annotation argument that contains a backticked `package` cannot hide a file, and 20000 spaces after `package` or `import` cost nothing). `JvmPackageName` and `INVISIBLE_` fail in every non-test source, in code and in simple, raw and escaped string values.
- Classes: every class under `com/furgo/launcher/core/` plus, in directories, every class whose `kotlin.Metadata` `pn` names a core package (a relocated class, itself a violation). Class references, descriptors and signatures get the full rules; string constants and other Utf8 entries get only the platform deny, so strings such as `"Light/dark;"` or `"Time;Lat/lon;Speed"` are fine.
- Gradle passes `coreguard.moduleDir`, `coreguard.classpath`, `coreguard.testClasses`, `coreguard.variant.<name>.classes` (the module's final class directories, from the public `ScopedArtifacts` `CLASSES` API for the `PROJECT` scope), and `coreguard.variant.<name>.jars` and `.sources`, each the path of a list file written by `coreGuardClasses<Variant>` (runtime-classpath jars, so release-only dependencies are scanned; compiled source directories). Every variant is scanned, flavors and extra build types included, and the test fails if the variants differ from the hygiene test's. All `src/*` except `test*` and `androidTest*`, the source directories and the jars are declared as test inputs.
- `verifyCoreGuardResults` finalizes `check`: every `*UnitTest` task must have run (or be up to date or from cache) and left a `CorePackageRuleTest` result file with at least 60 tests and no failure, error or skip, so `-x testDebugUnitTest`, a filter or a skipped task fails the build. A bare `testDebugUnitTest --tests ...` run is not checked.
- AGP has no release unit-test task, so the debug test task scans the release classes and compiles the release Kotlin and Java first. Measured extra time: about 0.6 s for `:app:compileReleaseKotlin :app:compileReleaseJavaWithJavac` after `--rerun-tasks` with a warm daemon (2026-12-01, tiny module); it grows with the module.
- Gradle drops class directories and classpath entries that do not exist, so a missing path is never reported by the guard; the non-vacuity assertions (`Clock.class` found in every variant) are what fail.
- Class entries are capped at 8 MB. Jar entries are read by name (core path) first; classes are parsed from memory, not streamed.
- Known gaps are listed in the KDoc: run-time-assembled names, all-caps class names in strings, class-shaped service-interface action strings (flagged), an `INVISIBLE_` name that never appears in source, Type annotations, dependency string constants, the main classes inside `classes.jar` on the debug unit-test classpath (scanned as a dependency; the variant directories are the authority), dependency classes checked against the named platform packages only, not against "any non-allowed package" (transitively), and classes from other first-party modules (`:vehicle-obd`, `:plugin-sdk`), which arrive as jars and are treated as dependencies, so a `kotlinx.*` bridge class there is not caught as first-party. ADR-0003 point 7 lists the last two as accepted gaps.

```
$ ./gradlew --no-build-cache --rerun-tasks :app:testDebugUnitTest --tests '*CorePackageRule*'
BUILD SUCCESSFUL
```

Mutation checks run on 2026-12-01, each reverted afterwards (the named tests fail): allowlist off (`compiledReferenceToFirstPartyOrDependencyOutsideCoreIsReported`); platform class paths, names or source patterns cut back to `android`/`androidx` (`compiledReferenceToOtherPlatformPackagesIsReported`, `platformPackagesBeyondAndroidAreReportedInSource`, `platformClassNameStringsBeyondAndroidAreReported`); import rule off (`importOutsideTheAllowedRootsIsReported`); first-party package set ignored (`firstPartyPackageOfAnyNameIsNonCore`); hidden-override check only for core files (`hiddenOverrideIsReportedInNonCoreSourcesToo`); `pn` ignored or relocation not reported (`classWhoseMetadataPackageIsCoreIsCoreWhereverItSits`); array unwrapping off (`arrayFormClassNameStringsAreReported`); package regex anchored to line start (`packageLineAfterFileAnnotationsOnOneLineStillMakesTheFileCore`); package read from the raw text (`commentedDecoyPackageLinesDoNotChangeWhatIsCore`); JUnit allowed outside test entries (`testFrameworkIsAllowedOnlyInTheTestEntriesGiven`). Real build: a `staging` build type with a core class using `android.os.Build` in `src/staging` fails `realClassesOfEveryVariantAreScanned` (and passes it when the test loop is cut back to `release`); a release-only jar dependency holding a core class that uses `android.os.Bundle` fails the same test, and passes when the jars are not scanned (that run skipped `checkDependencyDenylist`, which rejects file dependencies); a core file with `@file:JvmPackageName("zz.moved")` after `@file:Suppress` fails the source and the class test. With two temporary flavors (`free`, `paid`; four variants) the clean tree passes (65 tests), a core class in `src/free` fails the class test for `freeRelease`, and handing over no class directory for one variant fails `realClassesOfEveryVariantAreScanned` and `everyVariantEntryHandedOverIsScannedAndMustNotBeEmpty`. A new file in `src/staging` reruns `testDebugUnitTest` (not UP-TO-DATE). Jars come through `variant.runtimeConfiguration` as `android-classes-jar` without a lenient view (resolution failures fail loudly); the debug and release hand-overs hold `kotlin-stdlib`, `annotations-13.0` and the variant's `R.jar`, and the class directory is the kotlinc output only.

Second round of mutation checks, 2026-12-01, each reverted afterwards (the named tests fail): first-party classes in allowed roots not recognised (`moduleClassInAnAllowedRootPackageIsFirstParty`); the allowlist applied to string constants (`compiledStringLiteralsAreNotFalsePositives`); dependency classes not scanned (`dependencyClassInAllowedRootIsScannedForPlatformReferences`); unresolved classes passing (`allowedRootClassFoundNowhereIsUnresolved`); a platform jar trusted (`classFromAPlatformJarIsNotTrustedAsJavax`); `javax.microedition` and `kotlinx.coroutines.android` cut from the class, source or string deny (`coroutinesAndroidIsDeniedByName`, `javaxMicroeditionIsDeniedEvenWithoutAnyJar`); the package taken from the first regex match (`backtickedPackageIdentifierInAFileAnnotationDoesNotHideTheBridge`, `annotationsBeforeThePackageAreSkippedWhateverTheirShape`, `packageAndImportScansAreLinear`); raw strings blanked, escapes not decoded or exact-name-only in the hidden-override check (`hiddenOverrideInEveryLiteralFormIsReported`); extra source roots not walked (`sourceDirectoryOutsideSrcIsScannedWhenHandedOver`); the 8 MB cap off for directories or jars (`oversizedClassEntriesFailInsteadOfBeingRead`); `import static` not skipped (`javaImportOutsideTheAllowedRootsIsReported`); `variant.sources` not handed over (`realCoreSourcesHaveNoAndroidReference`). A first-party package written as 5000 dotted segments overflowed the regex that the first version built from the package set (found by `packageAndImportScansAreLinear`); the set is now matched by tokens and cut to 16 segments. Real build, each planted and removed: the b01 probe (a `kotlinx.zz.Bridge` whose package line follows a file annotation with a backticked `package`, imported by core) fails the source, class and variant tests; the b04 probe (the bridge in `kotlin.directories += "extra"`) is scanned (`variant.sources` lists `app/extra`) and fails; the b02 probe (a jar with `kotlinx/coroutines/android/AndroidFrames`, run with `-x checkDependencyDenylist` because T-005 rejects file dependencies) fails by name. `check -x testDebugUnitTest` and `testDebugUnitTest --tests '*CoreSeamsClock*' check` fail in `verifyCoreGuardResults`.

## Release APK size check (T-007)

`./gradlew :app:assembleRelease :app:checkReleaseApkSize` builds the release APK and fails when it is larger than the budget (REQ-ENG-028, NFR-PERF-008). `assembleRelease` is finalized by the check, so it also runs on a plain `assembleRelease`; `checkReleaseApkSize` alone builds the APK first.

- Budget: `build-logic/apk-size-budget.properties`, one entry `apk.maxBytes=15000000` (15 MB decimal, stricter than 15 MiB). It is the only place the number lives; `ApkSizeCheckTest` fails if it differs from the "at most N MB" in the NFR-PERF-008 row of `docs/specs/non-functional.md`, so a change shows in review in both files. A missing file, no entry, several entries, another key, a non-digit value or zero fails the task.
- What is measured: the byte length of the one `.apk` that AGP packages (`SingleArtifact.APK`, public API). Today that is `app-release-unsigned.apk` (no signing material); a signature would add a few KB, far below the margin. Compression and R8 settings are already inside the number, so no test depends on them. A very compressible asset adds little to the file; that is what installs download.
- Fails closed: no APK directory, no `.apk`, more than one `.apk` (a stale file, or ABI/density splits: splits are not supported, so enabling them makes the check fail until it is extended), a file that is not a zip or has no `AndroidManifest.xml`. The task always runs (never up to date; a test runs it twice and checks) and prints `APK size: <bytes> bytes (...) of budget <bytes> bytes (...)`.
- Defined in `build-logic/apk-size-check.gradle.kts`, applied from a delimited block in `app/build.gradle.kts` for each non-debug variant; the script reads its inputs when applied, so each application measures its own variant's APK directory (tested with two applications in one project). `check` depends on every `check<Variant>ApkSize`. Only APKs are measured: `package<Variant>` and `assemble<Variant>` are both finalized by the check, but `bundleRelease` (AAB) is not measured (ADR-0014 ships APKs); the CI step (T-252) is the backstop, and a bundle that is ever published needs its own check. `-x checkReleaseApkSize` skips it on a developer machine; only CI blocks that, and adding the step to `ci.yml` is a human task.
- `ApkSizeCheckTest` (`app/src/test/kotlin/com/furgo/launcher/apksize/`) runs the real script in one nested Gradle build over planted APKs (seeded data, fixed zip times, byte-exact sizes: budget exactly passes, budget + 1 fails, 15.5 MB asset fails with the real budget, missing/empty/duplicate/garbage APKs and bad budget files fail) and runs a wiring test against the real task graph. That wiring test guards against ACCIDENTAL breakage only, not tampering. For every `check*ApkSize` task it expects: `assemble<Variant>`, `package<Variant>` and `check` reach it; it is enabled; `onlyIf` evaluates true; its one action reports `Execute check`; its class name is the script's `ApkSizeCheck` (Gradle's `_Decorated` suffix allowed); `excludedTaskNames` is empty; its inputs are one directory `app/build/outputs/apk/<flavor>/<buildType>` matching the variant name plus the real budget file. Paths are relative to the repository root. The same test ties the "at most 15 MB" in `docs/specs/architecture.md` (section 2 table) to the budget. `onlyIf` and the action name are read by reflection from Gradle-internal types; if a Gradle upgrade breaks that, the test fails, not the build. The NFR parser strips HTML comments and fenced code blocks, splits cells on unescaped pipes only, accepts rows without a leading pipe, and requires exactly one NFR-PERF-008 row in both the raw and the stripped text; a target cell with `&`, `<`, `](`, quotes, backticks or non-ASCII characters is rejected. The test inputs and `-D` arguments are attached only to the unit-test tasks.

Residual risk (stated plainly): nothing inside the build can stop someone who edits the build. Any edit to `app/build.gradle.kts`, `build-logic/`, `settings.gradle.kts` or an init script can defeat both the task and the wiring test. Forms shown to work against the wiring test: a `doLast` that writes the `APK size:` report text; an action that describes itself as `Execute check`; a modified copy of the script; an abbreviated `-x` or exclusion name (for example `cRAS`); a decoy `outputs/apk` directory. The Gradle-written report does not close this either, since it can be forged the same way. The wiring test also evaluates `onlyIf` once, at snapshot, and cannot see `-x` on the command line. Only two things close the gap: human review of every build-file diff, and an independent size measurement in CI that stats the built APK against `build-logic/apk-size-budget.properties` itself (T-252).

```
$ ./gradlew :app:assembleRelease :app:checkReleaseApkSize
> Task :app:checkReleaseApkSize
APK size: 683378 bytes (0.68 MB) of budget 15000000 bytes (4.6%) for app-release-unsigned.apk
BUILD SUCCESSFUL in 5s
```

A 16 MB random file in `app/src/main/assets/` (removed afterwards) made `:app:assembleRelease` fail: `APK size: 16688374 bytes (16.69 MB) of budget 15000000 bytes (111.3%) ... over budget by 1688374 bytes`.
