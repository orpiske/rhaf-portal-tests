# Why fixtures keep their own records

The Quarkus MCP fixture records every tool call. This page explains why.

## A passing response is not enough

A test that calls a tool through Core sees only the response. The response
cannot show what the target did. Two cases show the problem:

- Core can return a success and never call the target.
- A target can apply a write and then return an error. If Core retries the
  call, the write happens twice.

The fixture keeps its own record of each call. It also keeps the effect of
each call on its synthetic state. A test reads this record from
`GET /control/state` and compares it with the response from Core.

## What the fixture proves

| Question | Evidence |
| --- | --- |
| Did the call reach the target? | `callCount` and `observations` |
| Did the target get the right arguments and types? | `observations[].arguments` |
| Did the call change state? | `effects` |
| Did a failed call change state? | `failureMode: "after"` applies the effect and then fails. |
| Did Core retry a failed call? | `callCount` stays the same after the failure. |

## What the fixture does not prove

A passing fixture test does not prove that RHAF Portal works. It proves that the
fixture works. Product tests must go through the real gateway.

## Same life cycle as Wanaku forwarding tests

The fixture follows the Wanaku
[test MCP fixture](https://github.com/wanaku-ai/wanaku-tests/tree/main/fixtures/test-mcp-server)
and its
[forwarding test life cycle](https://github.com/wanaku-ai/wanaku-tests/blob/main/mcp-forwarding-tests/src/test/java/ai/wanaku/test/forward/McpForwardingTestBase.java):

1. Build a separate server JAR.
2. Start it and check that it is ready.
3. Register its `/mcp` URL with the system under test.
4. Make assertions.
5. Remove the test registrations.
6. Stop the server.

## Missing evidence is a failure

If a required build output is missing, the test fails. It does not skip. A
skipped test is not proof that the product works.
