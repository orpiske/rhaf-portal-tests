# Troubleshooting

Find your symptom, then follow the fix. Each guide also has its own
"If it fails" table.

## Build and tests

| Symptom | Cause | Fix |
| --- | --- | --- |
| `release version 21 not supported` | JDK older than 21 | Install JDK 21. Set `JAVA_HOME`. Check with `java -version`. |
| Maven changes your source files | Spotless formats during `compile` | Review the changes and commit them. |
| `Fixture JAR is missing` or `Build the Camel Jolokia fixture from the reactor root` | Maven did not build the fixtures | Run Maven from the repository root. Do not run only `portal-tests`. |
| `No tests were executed` or `failIfNoTests` | The test filter matches nothing | Check the class name. `*Test.java` is Surefire. `*IT.java` needs `-Pcore-integration`. |
| Wildcard import error | Spotless forbids `import x.*;` | Import each class by name. |
| A required fixture or binary is missing and a test is skipped | A skip is not a pass | Fix the missing prerequisite. These tests must fail, not skip. |

## Core integration tests

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Set -Dcore.binary to the Core executable` | Property missing | Add `-Dcore.binary=<absolute path>`. |
| `Core executable is missing or cannot run` | Wrong path, or no execute permission | Run `ls -l <path>`. Run `chmod +x`. |
| OpenAPI client generation fails | `core.openapi` missing or wrong | Pass the absolute path to Core's `openapi.json`. |
| The tests compare schemas and fail | The binary and `openapi.json` are from different revisions | Build both from one checkout. Run `cargo openapi --check crates/rhaf-api/openapi.json`. |
| Deletion test cannot compile or load the C library | Not Linux, no `cc`, or a statically linked Core | Use Linux with `cc`. Use a dynamically linked Core. |
| `Process did not become ready at <URL>. See <log>` | Core or a fixture crashed at startup | Open the log in `portal-tests/target/core-integration/<scenario>-*/`. |
| `Process exited before shutdown with status N` | A process crashed during the test | Open the log that the message names. |
| `Core is already started` | A test called `startCore()` twice | Use `restartCore()`. |

## Fixtures

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Address already in use` (Quarkus, 8181) | Another process uses the port | Set `-Dquarkus.http.port=<port>`. |
| `Port 8779 seems to be in use` (Camel) | Another fixture or container runs | Stop it. Or set `-Dquarkus.http.port=<port>` and pass that URL to the script. |
| HTTP 401 from the Quarkus fixture | `FIXTURE_AUTH_TOKEN` is set | Send `Authorization: Bearer <token>`. |
| `quarkus-run.jar` not found | The fixture is not built | Run `mvn verify` from the repository root. |
| Tool missing from `tools/list` | Excluded by `enabledTools` | `POST /control/reset`, or add the tool to `enabledTools`. |
| `jq: command not found` | Check scripts need `jq` | Install `jq`. |
| `Missing MCP session ID` | The URL is not an MCP endpoint | Use a URL that ends in `/mcp`. |
| Connection refused on 8778 from a container | Port not published | Add `-p 127.0.0.1:8778:8778`. |

## Kubernetes and OpenShift

| Symptom | Cause | Fix |
| --- | --- | --- |
| `ImagePullBackOff` on Minikube | Image not loaded | Run `make -C fixtures/fixture-camel-jolokia image-minikube`. |
| `Set OPENSHIFT_REGISTRY to the existing registry host` | The registry has no `default-route` | Expose it, or set `OPENSHIFT_REGISTRY`. |
| `Select an OpenShift project with oc project` | No current project | Run `oc project <name>`. |
| `Set ingress.host to the test host name` | Ingress on, no host | Add `--set ingress.host=<host>`. |
| `404` from the Ingress | Wrong path | Use `/mcp`. The Ingress routes no other path. |
| TLS error from `curl` | Private CA | Set `CURL_CA_BUNDLE` to the CA file. |

## CI

| Symptom | Cause | Fix |
| --- | --- | --- |
| Workflow green, no image pushed | Missing secret, or not `main` | Set `QUAY_USERNAME` and `QUAY_PASSWORD` in the `publish` environment. |
| Saci worker image name is wrong | `CONTAINER_REGISTRY` or `CONTAINER_GROUP` is missing | Set both variables. |
| Build workflow did not start | Markdown-only change | Expected. Docs changes skip builds. |
| Core integration job fails at checkout | Bad `core_ref` or `core_repo` | Use an existing ref in a public repository. |

## Still stuck

1. Read the log files that the error names.
2. Search [existing issues](https://github.com/rhaf-ai/rhaf-portal-tests/issues).
3. Open an issue. Include the command, the Core and fixture revisions, and the logs.
