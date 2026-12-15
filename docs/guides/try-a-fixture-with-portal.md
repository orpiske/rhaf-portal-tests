# Try a fixture with Portal

**You will:** register the Camel Jolokia fixture with Portal Core and list its tools.
**Time:** about 10 minutes. **Needs:** see the checklist.

## Before you start

| Need | Check with |
| --- | --- |
| Portal Core runs on port 8080 and can reach `localhost:8779` | `curl --fail http://localhost:8080/api/v1/tools` |
| The Portal CLI at `./build/rhaf-portal-cli`. Build it in the operator checkout and run all CLI commands from there. | `./build/rhaf-portal-cli --help` |
| The Wanaku CLI is on your `PATH` | `wanaku --version` |
| Podman | `podman --version` |

## Steps

1. Start the fixture in a terminal. Leave it running.

   ```sh
   podman run --rm --name fixture-camel-jolokia -p 127.0.0.1:8779:8779 \
     quay.io/rhaf-ai/rhaf-portal-tests-fixture-camel-jolokia:latest
   ```

2. In another terminal, register the MCP endpoint with Core.

   ```sh
   ./build/rhaf-portal-cli create camel-jolokia --core-url http://localhost:8080 \
     --address http://localhost:8779/mcp --namespace-base jolokia
   ```

3. Check the registration.

   ```sh
   ./build/rhaf-portal-cli get camel-jolokia --core-url http://127.0.0.1:8080
   ```

   Expected result: the state is `active`.

   ```text
   Name: "camel-jolokia"
   State: active
   Address: "http://localhost:8779/mcp"
   Namespace base: "jolokia"
   ```

4. List the registered tools.

   ```sh
   wanaku tools list --no-auth --host http://localhost:8080
   ```

## Check that it worked

The list holds these tools in the `jolokia-all` namespace. Their type is
`mcp-forward` and their URI is `http://localhost:8779/mcp`.

- `listMBeans`
- `listMBeanAttributes`
- `readMBeanAttribute`
- `writeMBeanAttribute`
- `listMBeanOperations`
- `executeMBeanOperation`

## If it fails

| Symptom | Cause | Fix |
| --- | --- | --- |
| State is not `active` | Core cannot reach the fixture | Run `curl http://localhost:8779/mcp` from the Core host. |
| No Jolokia tools in the list | Wrong namespace or an old registration | Check the namespace base and run step 3 again. |
| `port is already allocated` in step 1 | Another process uses 8779 | Stop it, or map another host port and change `--address`. |

## Next

- [Run the Core integration tests](run-core-integration-tests.md), which automate this flow
- [Start the Quarkus fixture](start-the-quarkus-fixture.md), which gives fault controls
