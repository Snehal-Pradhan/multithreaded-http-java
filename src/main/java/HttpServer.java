import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Date;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

public class HttpServer {
    private static final int DEFAULT_PORT = 8080;
    private static final int DEFAULT_POOL_SIZE = 20;
    private static final String DEFAULT_WEB_ROOT = "./webroot";
    private static final int SOCKET_READ_TIMEOUT_MS = 30_000;

    private final int requestedPort;
    private final int poolSize;
    private final ExecutorService threadPool;
    private final Path webRoot;

    private final AtomicLong requestCounter = new AtomicLong(0);
    private final long startTime = System.currentTimeMillis();

    private ServerSocket serverSocket;
    private volatile boolean running;
    private Thread acceptThread;

    public HttpServer(int port, int poolSize, Path webRoot) {
        this.requestedPort = port;
        this.poolSize = poolSize;
        this.threadPool = Executors.newFixedThreadPool(poolSize);
        this.webRoot = webRoot.toAbsolutePath().normalize();
    }

    public void start() throws IOException {
        serverSocket = new ServerSocket(requestedPort);
        serverSocket.setReuseAddress(true);
        running = true;

        acceptThread = new Thread(this::acceptLoop, "http-accept");
        acceptThread.start();

        System.out.println("=================================");
        System.out.println("HTTP Server started successfully!");
        System.out.println("Server running on port: " + getPort());
        System.out.println("Thread pool size: " + poolSize);
        System.out.println("Web root directory: " + webRoot);
        System.out.println("=================================");
        System.out.println("Web Interface:");
        System.out.println("  http://localhost:" + getPort());
        System.out.println("API Endpoints:");
        System.out.println("  http://localhost:" + getPort() + "/api/stats");
        System.out.println("  http://localhost:" + getPort() + "/api/time");
        System.out.println("  http://localhost:" + getPort() + "/api/echo");
        System.out.println("  http://localhost:" + getPort() + "/api/health");
        System.out.println("=================================");
        System.out.println("Server is ready to accept connections...\n");
    }

    public int getPort() {
        return serverSocket != null ? serverSocket.getLocalPort() : requestedPort;
    }

    public long getRequestCount() {
        return requestCounter.get();
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket clientSocket = serverSocket.accept();
                threadPool.execute(() -> handleHTTPRequest(clientSocket));
            } catch (IOException ex) {
                if (running) {
                    System.err.println("Error accepting connection: " + ex.getMessage());
                }
            }
        }
    }

    public void shutdown() {
        running = false;
        if (serverSocket != null) {
            try {
                serverSocket.close();
            } catch (IOException ignored) {
            }
        }
        if (acceptThread != null) {
            try {
                acceptThread.join(2000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
        threadPool.shutdown();
    }

    public void handleHTTPRequest(Socket clientSocket) {
        long requestId = requestCounter.incrementAndGet();

        try {
            clientSocket.setSoTimeout(SOCKET_READ_TIMEOUT_MS);
            BufferedReader in = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
            OutputStream dataOut = clientSocket.getOutputStream();

            String input = in.readLine();
            if (input == null || input.isEmpty()) {
                return;
            }

            System.out.println("Request #" + requestId + ": " + input);

            String[] tokens = input.split(" ");
            if (tokens.length < 2) {
                return;
            }

            String method = tokens[0].toUpperCase();
            String requestPath = tokens[1];

            String remoteAddress = clientSocket.getInetAddress().getHostAddress();

            if (requestPath.startsWith("/api/")) {
                handleAPIRequest(requestPath, method, dataOut);
                System.out.println("API request #" + requestId + " handled: " + requestPath);
            } else if (method.equals("GET")) {
                serveFile(requestPath, remoteAddress, dataOut);
            } else {
                sendError(dataOut, 501, "Not Implemented", "501 - Not Implemented",
                        "Method " + method + " is not supported by this server.");
            }

        } catch (IOException ex) {
            System.err.println("Error handling request #" + requestId + ": " + ex.getMessage());
        } finally {
            try {
                clientSocket.close();
            } catch (IOException ex) {
                System.err.println("Error closing connection: " + ex.getMessage());
            }
        }
    }

    private void serveFile(String requestPath, String remoteAddress, OutputStream dataOut) throws IOException {
        Path file = resolvePath(requestPath);
        if (file == null) {
            sendError(dataOut, 400, "Bad Request", "400 - Bad Request",
                    "The requested path is invalid.");
            return;
        }

        if (Files.isRegularFile(file)) {
            long fileLength = Files.size(file);
            String contentType = getContentType(file.getFileName().toString());

            PrintWriter out = new PrintWriter(dataOut);
            out.println("HTTP/1.1 200 OK");
            out.println("Server: Java HTTP Server 1.0");
            out.println("Date: " + new Date());
            out.println("Content-Type: " + contentType);
            out.println("Content-Length: " + fileLength);
            out.println();
            out.flush();

            Files.copy(file, dataOut);
            dataOut.flush();

            System.out.println("File " + requestPath + " sent to " + remoteAddress);
        } else {
            sendError(dataOut, 404, "File Not Found", "404 - File Not Found",
                    "The file <strong>" + requestPath + "</strong> was not found on this server.");
        }
    }

    private Path resolvePath(String requestPath) throws IOException {
        String decoded = URLDecoder.decode(requestPath, StandardCharsets.UTF_8);
        if (decoded.endsWith("/")) {
            decoded += "index.html";
        }
        Path resolved = webRoot.resolve(decoded.substring(1)).normalize();
        if (!resolved.startsWith(webRoot)) {
            return null;
        }
        return resolved;
    }

    private void sendError(OutputStream dataOut, int statusCode, String reason, String title, String message)
            throws IOException {
        String body = "<!DOCTYPE html>\n" +
                "<html><head><title>" + title + "</title></head>\n" +
                "<body style='font-family: Arial, sans-serif; text-align: center; padding: 50px;'>\n" +
                "<h1>" + statusCode + " - " + title + "</h1>\n" +
                "<p>" + message + "</p>\n" +
                "<p><a href='/'>Go to Home Page</a></p>\n" +
                "</body></html>";
        byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);

        PrintWriter out = new PrintWriter(dataOut);
        out.println("HTTP/1.1 " + statusCode + " " + reason);
        out.println("Server: Java HTTP Server 1.0");
        out.println("Date: " + new Date());
        out.println("Content-Type: text/html; charset=UTF-8");
        out.println("Content-Length: " + bodyBytes.length);
        out.println();
        out.flush();
        dataOut.write(bodyBytes);
        dataOut.flush();
    }

    private void handleAPIRequest(String path, String method, OutputStream dataOut) throws IOException {
        String jsonResponse;
        String status = "200 OK";

        switch (path) {
            case "/api/stats":
                jsonResponse = getServerStats();
                break;
            case "/api/time":
                jsonResponse = getCurrentTime();
                break;
            case "/api/echo":
                jsonResponse = "{\"message\": \"Hello from API!\", \"method\": \"" + method + "\", \"timestamp\": \""
                        + new Date() + "\"}";
                break;
            case "/api/health":
                jsonResponse = "{\"status\": \"healthy\", \"uptime\": \"" + getUptimeSeconds() + " seconds\"}";
                break;
            default:
                jsonResponse = "{\"error\": \"API endpoint not found\", \"path\": \"" + path
                        + "\", \"availableEndpoints\": [\"/api/stats\", \"/api/time\", \"/api/echo\", \"/api/health\"]}";
                status = "404 Not Found";
        }

        byte[] bodyBytes = jsonResponse.getBytes(StandardCharsets.UTF_8);

        PrintWriter out = new PrintWriter(dataOut);
        out.println("HTTP/1.1 " + status);
        out.println("Server: Java HTTP Server 1.0");
        out.println("Date: " + new Date());
        out.println("Content-Type: application/json; charset=UTF-8");
        out.println("Access-Control-Allow-Origin: *");
        out.println("Content-Length: " + bodyBytes.length);
        out.println();
        out.flush();
        dataOut.write(bodyBytes);
        dataOut.flush();
    }

    private String getServerStats() {
        long uptimeSeconds = getUptimeSeconds();
        int activeThreads = Thread.activeCount();
        Runtime runtime = Runtime.getRuntime();
        long totalMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        long usedMemory = totalMemory - freeMemory;

        return String.format(
                "{" +
                        "\"requests\": %d, " +
                        "\"uptime\": \"%d seconds\", " +
                        "\"activeThreads\": %d, " +
                        "\"startTime\": \"%s\", " +
                        "\"currentTime\": \"%s\", " +
                        "\"memoryUsed\": \"%d KB\", " +
                        "\"memoryTotal\": \"%d KB\"" +
                        "}",
                requestCounter.get(),
                uptimeSeconds,
                activeThreads,
                new Date(startTime),
                new Date(),
                usedMemory / 1024,
                totalMemory / 1024
        );
    }

    private String getCurrentTime() {
        Date now = new Date();
        return String.format(
                "{\"currentTime\": \"%s\", \"timestamp\": %d, \"timezone\": \"%s\"}",
                now.toString(),
                now.getTime(),
                System.getProperty("user.timezone")
        );
    }

    private long getUptimeSeconds() {
        return (System.currentTimeMillis() - startTime) / 1000;
    }

    static String getContentType(String fileName) {
        if (fileName.endsWith(".html") || fileName.endsWith(".htm")) {
            return "text/html";
        } else if (fileName.endsWith(".css")) {
            return "text/css";
        } else if (fileName.endsWith(".js")) {
            return "text/javascript";
        } else if (fileName.endsWith(".png")) {
            return "image/png";
        } else if (fileName.endsWith(".jpg") || fileName.endsWith(".jpeg")) {
            return "image/jpeg";
        } else if (fileName.endsWith(".gif")) {
            return "image/gif";
        } else if (fileName.endsWith(".ico")) {
            return "image/x-icon";
        } else if (fileName.endsWith(".json")) {
            return "application/json";
        } else {
            return "text/plain";
        }
    }

    public static void main(String[] args) {
        int port = parseArg(args, 0, DEFAULT_PORT);
        int poolSize = parseArg(args, 1, DEFAULT_POOL_SIZE);
        Path webRoot = Paths.get(args.length > 2 ? args[2] : DEFAULT_WEB_ROOT);

        HttpServer server = new HttpServer(port, poolSize, webRoot);
        Runtime.getRuntime().addShutdownHook(new Thread(server::shutdown, "http-shutdown"));

        try {
            server.start();
        } catch (IOException ex) {
            System.err.println("Server error: " + ex.getMessage());
            server.shutdown();
            System.exit(1);
        }
    }

    private static int parseArg(String[] args, int index, int defaultValue) {
        if (args.length <= index) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(args[index]);
        } catch (NumberFormatException ex) {
            System.err.println("Invalid argument '" + args[index] + "', using default " + defaultValue);
            return defaultValue;
        }
    }
}
