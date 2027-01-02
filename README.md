# QueryDelta

Compare two Hibernate SQL logs in IntelliJ IDEA and summarize changes in
query counts for code review. The first demo is under development.

## Development

Use JDK 21 and the checked-in Gradle 8.14.3 wrapper. The build uses Kotlin
2.1.20, JUnit Jupiter 5.12.2 and IntelliJ Platform Gradle Plugin 2.10.5.
The only configured target is IntelliJ IDEA Community 2025.2.4
(`IC-252.27397.103`). A successful build does not establish IDE compatibility.

Run from the repository root. On Windows (PowerShell):

```powershell
.\gradlew.bat clean :core:test :intellij-plugin:buildPlugin
.\gradlew.bat :intellij-plugin:runIde
```

On Linux or macOS:

```sh
./gradlew clean :core:test :intellij-plugin:buildPlugin
./gradlew :intellij-plugin:runIde
```

- For core tests alone, run `./gradlew --configure-on-demand :core:test`.
  The HTML report is at `core/build/reports/tests/test/index.html`.
- The first full build downloads the IDE. The unsigned archive is
  `intellij-plugin/build/distributions/QueryDelta-0.1.0-SNAPSHOT.zip`.
- Run the second command in a graphical session. Open a scratch project,
  choose **View → Tool Windows → QueryDelta**, and check that the input limit
  reads **10 MiB per log**. Close the sandbox and verify Gradle exits successfully.
- The [CI workflow](.github/workflows/build.yml) tests and packages pull requests
  targeting `develop` and pushes to `develop`. It does not publish or sign a plugin.

## Licensing

The source is publicly visible. All rights in original QueryDelta material
are reserved subject to the exceptions in the [source notice](LICENSE).
Official plugin releases will have separate end-user terms.

## Feedback

Please use issues for feedback and synthetic examples only. Do not post
production logs, personal data, credentials, or proprietary SQL.
External code contributions are on hold until contribution terms are defined.
