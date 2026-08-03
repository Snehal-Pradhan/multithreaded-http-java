# Multi-threaded HTTP Server

A concurrent HTTP/1.1 server implemented from scratch in Java using a fixed-size thread pool, RESTful API endpoints, and a static web interface. Built to demonstrate core Java skills: concurrency, socket programming, the HTTP protocol, and security awareness.

## Features

- **Thread pool**: fixed-size `ExecutorService` handles requests concurrently without creating a thread per connection; a dedicated accept thread hands each `Socket` to the pool, bounding simultaneous connections and preventing resource exhaustion under load
- **Thread-safe metrics**: `AtomicLong` request counter, uptime, and memory monitoring
- **Static file serving**: MIME-type detection; files streamed with `Files.copy` instead of being buffered into memory, so large files don't exhaust heap
- **RESTful API**: `/api/stats`, `/api/time`, `/api/echo`, `/api/health` returning JSON
- **Security**: URL decoding + path normalization resolves every request against the web root and rejects anything that escapes it with `400`, blocking both plain `..` and percent-encoded (`%2e%2e`) traversal
- **Graceful shutdown**: SIGINT/SIGTERM stops the accept loop and thread pool cleanly
- **Configurable**: port, pool size, and web root passed as CLI arguments
- **Resource management**: sockets closed in `finally`, try-with-resources streams, and a read timeout so idle connections can't pin worker threads
- **Tested**: JUnit 5 integration tests including traversal attacks, 404/501 handling, API checks, and a 50-request concurrency test
- **Web interface**: HTML5/CSS3/JavaScript frontend with live stats, a contact form, and built-in load testing (see `webroot/`)
- **Scope**: one request per connection (no HTTP keep-alive/pipelining), no HTTPS, authentication, or rate limiting, and hand-built JSON responses — natural next steps are a router, a serialization library, and a logging framework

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

## Testing

`HttpServerTest` covers:
- Static file serving and MIME types
- 404 for missing files, 501 for unsupported methods
- Plain and URL-encoded path traversal (must be blocked)
- API endpoints (stats JSON, unknown endpoint 404)
- 50 concurrent requests against a single server instance
- Content-type mapping unit test

