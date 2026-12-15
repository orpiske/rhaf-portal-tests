# Start the Camel Jolokia fixture

**You will:** run a Camel route with a Jolokia MCP agent and check it.
**Time:** about 10 minutes. **Needs:** JDK 21 and Maven, or Podman. The check
scripts need Bash, `curl` and `jq`.

The route logs a greeting on a timer. An embedded Jolokia agent exposes the
route MBeans over HTTP. The Jolokia MCP agent exposes the same MBeans over MCP.
For all settings, see the [fixture reference](../reference/fixture-camel-jolokia.md).

## Start it from the JVM

1. Build the fixture.

   ```sh
   cd fixtures/fixture-camel-jolokia
   mvn clean package
   ```

2. Start it. Leave it running.

   ```sh
   java --add-opens=java.base/java.lang=ALL-UNNAMED \
     -Djava.util.logging.manager=org.jboss.logmanager.LogManager \
     -Dquarkus.http.host=127.0.0.1 -Dquarkus.log.file.enable=false \
     -javaagent:target/agents/jolokia-mcp-agent-jvm.jar \
     -cp 'target/camel-jolokia.jar:target/lib/*' ai.rhaf.portal.fixtures.jolokia.FixtureMain
   ```

3. In a second terminal, in the same directory, run the checks.

   ```sh
   scripts/test-jolokia.sh
   scripts/test-mcp.sh
   ```

## Start it in a container

1. From the repository root, build the image.

   ```sh
   podman build -t localhost/camel-jolokia \
     -f fixtures/fixture-camel-jolokia/Containerfile fixtures/fixture-camel-jolokia
   ```

2. Run it. To change the route, set `GREETING` and `TIMER_PERIOD`.

   ```sh
   podman run --rm --name camel-jolokia \
     -p 127.0.0.1:8778:8778 -p 127.0.0.1:8779:8779 \
     -e GREETING="Hello from Camel" -e TIMER_PERIOD=1000 localhost/camel-jolokia
   ```

3. After the container logs the greeting, run the checks from the repository
   root in another terminal.

   ```sh
   fixtures/fixture-camel-jolokia/scripts/test-jolokia.sh
   fixtures/fixture-camel-jolokia/scripts/test-mcp.sh
   ```

To use the published image, replace `localhost/camel-jolokia` with
`quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia:latest`.

## Check that it worked

- `test-jolokia.sh` prints the route MBean name, for example
  `org.apache.camel:context=CamelJolokia,type=routes,name="hello"`.
- `test-mcp.sh` prints `<that MBean name> is Started`.

Both scripts accept an endpoint URL as their only argument.

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| `Port 8779 seems to be in use` | Another fixture is running | Stop it, or set `-Dquarkus.http.port` and pass that URL to `test-mcp.sh`. |
| `jq: command not found` | `jq` is missing | Install `jq`. |
| `Failed to connect` on 8778 | The container did not publish the port | Add `-p 127.0.0.1:8778:8778`. |
| `Missing MCP session ID` | The URL is not the MCP endpoint | Use `http://127.0.0.1:8779/mcp`. |

## Next

- [Deploy to Minikube](deploy-camel-fixture-to-minikube.md)
- [Deploy to OpenShift](deploy-camel-fixture-to-openshift.md)
- [Try a fixture with Portal](try-a-fixture-with-portal.md)
