# Multi-threaded HTTP Server

A concurrent HTTP/1.1 server implemented from scratch in Java using a fixed-size thread pool, RESTful API endpoints, and a static web interface. Built to demonstrate core Java skills: concurrency, socket programming, the HTTP protocol, and security awareness.

## Features

- **Thread pool**: fixed-size `ExecutorService` handles requests concurrently without creating a thread per connection
- **Thread-safe metrics**: `AtomicLong` request counter, uptime, and memory monitoring
- **Static file serving**: MIME-type detection, streaming via `Files.copy` (no full-file buffering)
- **RESTful API**: `/api/stats`, `/api/time`, `/api/echo`, `/api/health` returning JSON
- **Security**: URL decoding + path normalization blocks directory traversal (`..` and `%2e%2e` variants)
- **Graceful shutdown**: SIGINT/SIGTERM shuts down the accept loop and thread pool cleanly
- **Configurable**: port, pool size, and web root passed as CLI arguments
- **Tested**: JUnit 5 integration tests including a 50-request concurrency test

## API

| Endpoint | Method | Description |
|----------|--------|-------------|
| `/api/stats` | GET | Server statistics and metrics (JSON) |
| `/api/time` | GET | Current server time with timestamp and timezone |
| `/api/echo` | GET | Echo service returning method and timestamp |
| `/api/health` | GET | Health check with uptime |

## Requirements

- Java 17 or higher
- Maven 3.6+

## Build and Test

```bash
mvn test      # run the test suite
mvn package   # build the executable jar
```

## Run

```bash
java -jar target/http-server-1.0.0.jar [port] [poolSize] [webRoot]
```

Defaults: `port=8080`, `poolSize=20`, `webRoot=./webroot`.

Examples:

```bash
java -jar target/http-server-1.0.0.jar                    # defaults
java -jar target/http-server-1.0.0.jar 9090 50            # custom port and pool
java -jar target/http-server-1.0.0.jar 8080 20 /var/www   # custom web root
```

Or run from source:

```bash
mvn exec:java -Dexec.args="8080 20 ./webroot"
```

Then open `http://localhost:8080` in a browser or hit an API endpoint:

```bash
curl http://localhost:8080/api/stats
curl --path-as-is http://localhost:8080/../secret.txt    # expect 400 (traversal blocked)
```

## Project Structure

```
multithreaded-http-server/
├── pom.xml                             # Maven build (JUnit 5, exec + jar plugins)
├── src/
│   ├── main/java/
│   │   └── HttpServer.java             # Server implementation
│   └── test/java/
│       └── HttpServerTest.java         # Integration + unit tests
└── webroot/                            # Static web content
    ├── index.html
    ├── about.html
    ├── style.css
    └── script.js
```

## Implementation Notes

### Concurrency
A fixed-size thread pool (`Executors.newFixedThreadPool`) bounds the number of simultaneous connections, preventing resource exhaustion under load. A dedicated accept thread hands each accepted `Socket` to the pool. The request counter uses `AtomicLong` for thread-safe visibility across all worker threads.

### Security
Request paths are URL-decoded and resolved against the web root with `normalize()`. If the normalized path escapes the web root, the request is rejected with `400 Bad Request`. This closes both plain `..` traversal and percent-encoded (`%2e%2e`) variants.

### Resource Management
Sockets are closed in a `finally` block; the input/output streams use try-with-resources. Files are streamed to the response with `Files.copy` instead of being read into memory, so large files do not exhaust heap. A socket read timeout prevents worker threads from being pinned by idle connections.

## Testing

`HttpServerTest` covers:
- Static file serving and MIME types
- 404 for missing files, 501 for unsupported methods
- Plain and URL-encoded path traversal (must be blocked)
- API endpoints (stats JSON, unknown endpoint 404)
- 50 concurrent requests against a single server instance
- Content-type mapping unit test

## Known Limitations

- Handles one request per connection (no HTTP keep-alive / pipelining)
- No HTTPS/TLS, authentication, or rate limiting
- Single-file implementation; a router and logging framework would be the next refactor
- API responses are hand-built JSON strings rather than serialized objects

## Skills Demonstrated

- **Java core**: I/O streams, exception handling, collections, NIO `Path`/`Files`
- **Concurrency**: `ExecutorService`, `AtomicLong`, thread-safe state
- **Networking**: sockets, HTTP request parsing, status codes, MIME types
- **Security**: input validation, path traversal prevention
- **Tooling**: Maven build, JUnit 5 testing
- **Frontend**: HTML5, CSS3, JavaScript ES6+ (see `webroot/`)
