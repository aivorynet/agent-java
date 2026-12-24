# Changelog

All notable changes to the AIVory Monitor Java Agent will be documented in this file.

This project adheres to [Semantic Versioning](https://semver.org/).

## [1.1.0] - 2026-12-23

### Changed
- The agent reports uncaught exceptions, error logs (Log4j 2 and Logback) and `AIVoryAgent.captureException(...)`. It no longer reports each exception that a method throws, because programs and libraries throw and handle many. Set `capture_thrown=true` (`AIVORY_CAPTURE_THROWN`) for the old behaviour
- The default depth for variable capture is 3

### Fixed
- A program with the agent did not end, because the threads of the WebSocket kept it alive
- At most 100 reports wait. When more come, repeats of a waiting error go first, so a flood of one error hides no other error
- The agent connects again when the backend was not reachable at the start or after a lost network
- Errors wait in a queue until the login is complete, and the JVM waits up to 3 seconds at the end to send them
- Several `include` patterns work together
- Frames contain a file path

### Added
- Secrets are removed before a report leaves the process
- The causes of an exception, and `AIVoryAgent.flush(...)`

## [1.0.1] - 2026-02-27

### Changed
- Updated WebSocket endpoint to `wss://api.aivory.net/monitor/agent`

## [1.0.0] - 2026-02-16

### Added
- ByteBuddy-based bytecode instrumentation for exception interception
- Automatic uncaught exception capture with full stack traces
- Local variable capture at exception throw sites
- Non-breaking breakpoint support via backend commands
- WebSocket connection to AIVory backend with automatic reconnection
- Configurable sampling rate and capture depth
- Include/exclude patterns for class filtering
- Spring Boot, Micronaut, and Quarkus framework support
- JVM property and environment variable configuration
- Heartbeat and metrics reporting
