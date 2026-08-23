# Contributing to Ksui

## JVM tests and coverage

Run the complete JVM test and coverage gate from the repository root:

```shell
./gradlew jvmCoverageCheck
```

This uses Kover's native IntelliJ coverage engine. It runs the JVM tests for `ksui-core`, `ksui`, and `ksui-grpc`, creates aggregate and per-module reports, prints the line summary, and verifies both line and branch coverage. JavaScript and native target coverage are not included. Credential-dependent tests under `e2e` are skipped unless `KSUI_TEST_PRIVATE_KEY` is set.

The enforced minimums are:

| Scope | Lines | Branches |
| --- | ---: | ---: |
| Aggregate | 55% | 40% |
| Core | 65% | 45% |
| GraphQL | 45% | 30% |
| gRPC | 45% | 35% |

Reports are written to `build/reports/kover` at the root and in each library module. Each location contains an HTML report under `html/` and a JaCoCo-compatible `report.xml`. CI uploads all of these directories as the `jvm-coverage` artifact for 14 days, including when verification fails.

The underlying native Kover tasks use the custom `Coverage` variant suffix:

- `koverHtmlReportCoverage`
- `koverXmlReportCoverage`
- `koverLogCoverage`
- `koverVerifyCoverage`

Prefix a task with a module path to run it for one library, for example `./gradlew :ksui-core:koverLogCoverage`.

Coverage includes committed production code from `commonMain`, `androidJvmMain`, and `jvmMain`, including vendored source. Generated Apollo, protobuf/gRPC, Google protocol, and Kotlin serializer implementation classes are excluded from reports and verification.
