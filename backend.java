import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.Executors;

public class backend {

    /*
     * =========================================================
     * Sarah Store Backend
     * =========================================================
     *
     * JDK 17+
     *
     * هذا الملف يعمل كـ API Server خفيف بدون Dependencies
     * خارجية، التزامًا بشرط "6 ملفات فقط".
     *
     * Firebase Authentication / Firestore / Storage يتم
     * التعامل معها أساسًا من firebase.js.
     *
     * هذا الـBackend يوفر:
     *
     * - Health Check
     * - REST API
     * - CORS
     * - Google Apps Script Gateway
     * - JSON Responses
     * - Security Headers
     * - Basic API protection
     * - Request logging
     * - Error handling
     *
     * =========================================================
     */


    // ---------------------------------------------------------
    // Server Configuration
    // ---------------------------------------------------------

    private static final int PORT = 8080;

    private static final int BACKLOG = 100;

    private static final int REQUEST_TIMEOUT_SECONDS = 15;

    /*
     * رابط Google Apps Script الذي أعطيتني إياه.
     *
     * مهم:
     * هذا رابط Web App عام، لذلك لا نضع فيه أي Secret.
     */
    private static final String APPS_SCRIPT_URL =
            "https://script.google.com/macros/s/AKfycbw7bkBEgSDZhorvpZIY-t2kNVWHTiUzYWro-lyHGi2CgMdbju2OlIduImJdNPYlo_uy1Q/exec";


    /*
     * لا تضع Password أو Firebase Service Account هنا.
     *
     * لو احتجنا Secret حقيقي لاحقًا:
     *
     * SARAH_API_SECRET
     *
     * يكون Environment Variable.
     */
    private static final String API_SECRET =
            System.getenv("SARAH_API_SECRET");


    private static final HttpClient HTTP_CLIENT =
            HttpClient.newBuilder()
                    .connectTimeout(
                            Duration.ofSeconds(
                                    REQUEST_TIMEOUT_SECONDS
                            )
                    )
                    .followRedirects(
                            HttpClient.Redirect.NORMAL
                    )
                    .build();


    // ---------------------------------------------------------
    // Main
    // ---------------------------------------------------------

    public static void main(String[] args) {

        try {

            HttpServer server =
                    HttpServer.create(
                            new java.net.InetSocketAddress(
                                    PORT
                            ),
                            BACKLOG
                    );


            // -------------------------------------------------
            // Routes
            // -------------------------------------------------

            server.createContext(
                    "/health",
                    new HealthHandler()
            );


            server.createContext(
                    "/api",
                    new ApiHandler()
            );


            server.createContext(
                    "/api/store",
                    new StoreHandler()
            );


            server.createContext(
                    "/api/sync",
                    new SyncHandler()
            );


            server.createContext(
                    "/api/apps-script",
                    new AppsScriptHandler()
            );


            // -------------------------------------------------
            // Thread Pool
            // -------------------------------------------------

            server.setExecutor(
                    Executors.newFixedThreadPool(
                            20
                    )
            );


            System.out.println(
                    "=========================================="
            );

            System.out.println(
                    "       SARAH STORE BACKEND"
            );

            System.out.println(
                    "=========================================="
            );

            System.out.println(
                    "Server: http://localhost:" +
                    PORT
            );

            System.out.println(
                    "Health: http://localhost:" +
                    PORT +
                    "/health"
            );

            System.out.println(
                    "=========================================="
            );


            server.start();


        } catch (
                Exception error
        ) {

            System.err.println(
                    "Backend startup failed:"
            );

            error.printStackTrace();

        }

    }


    // =========================================================
    // Base Handler
    // =========================================================

    private static abstract class BaseHandler
            implements HttpHandler {


        @Override
        public final void handle(
                HttpExchange exchange
        ) throws IOException {

            long started =
                    System.currentTimeMillis();


            try {

                applySecurityHeaders(
                        exchange
                );


                /*
                 * CORS Preflight
                 */
                if (
                        "OPTIONS".equalsIgnoreCase(
                                exchange
                                        .getRequestMethod()
                        )
                ) {

                    sendEmpty(
                            exchange,
                            204
                    );

                    return;

                }


                handleRequest(
                        exchange
                );


            } catch (
                    Exception error
            ) {

                System.err.println(
                        "Request error: "
                        + error.getMessage()
                );


                error.printStackTrace();


                sendJson(
                        exchange,
                        500,
                        jsonError(
                                "حدث خطأ داخلي في الخادم."
                        )
                );


            } finally {

                long elapsed =
                        System.currentTimeMillis()
                        - started;


                System.out.println(
                        "["
                        + Instant.now()
                        + "] "
                        + exchange
                                .getRequestMethod()
                        + " "
                        + exchange
                                .getRequestURI()
                        + " "
                        + elapsed
                        + "ms"
                );


                exchange.close();

            }

        }


        protected abstract void handleRequest(
                HttpExchange exchange
        ) throws Exception;

    }


    // =========================================================
    // Security Headers
    // =========================================================

    private static void applySecurityHeaders(
            HttpExchange exchange
    ) {

        Headers headers =
                exchange.getResponseHeaders();


        headers.set(
                "Access-Control-Allow-Origin",
                "*"
        );


        headers.set(
                "Access-Control-Allow-Methods",
                "GET, POST, PUT, PATCH, DELETE, OPTIONS"
        );


        headers.set(
                "Access-Control-Allow-Headers",
                "Content-Type, Authorization, X-API-Key"
        );


        headers.set(
                "Content-Type",
                "application/json; charset=UTF-8"
        );


        headers.set(
                "X-Content-Type-Options",
                "nosniff"
        );


        headers.set(
                "X-Frame-Options",
                "DENY"
        );


        headers.set(
                "Referrer-Policy",
                "strict-origin-when-cross-origin"
        );


        headers.set(
                "Cache-Control",
                "no-store"
        );

    }


    // =========================================================
    // Health Handler
    // =========================================================

    private static class HealthHandler
            extends BaseHandler {


        @Override
        protected void handleRequest(
                HttpExchange exchange
        ) throws IOException {


            if (
                    !"GET".equalsIgnoreCase(
                            exchange
                                    .getRequestMethod()
                    )
            ) {

                sendJson(
                        exchange,
                        405,
                        jsonError(
                                "Method Not Allowed"
                        )
                );

                return;

            }


            String response =
                    """
                    {
                      "success": true,
                      "service": "Sarah Store Backend",
                      "status": "online"
                    }
                    """;


            sendJson(
                    exchange,
                    200,
                    response
            );

        }

    }


    // =========================================================
    // Generic API Handler
    // =========================================================

    private static class ApiHandler
            extends BaseHandler {


        @Override
        protected void handleRequest(
                HttpExchange exchange
        ) throws IOException {

            String path =
                    exchange
                            .getRequestURI()
                            .getPath();


            String response =
                    "{"
                    + "\"success\":true,"
                    + "\"service\":\"Sarah Store API\","
                    + "\"path\":"
                    + quote(path)
                    + "}";


            sendJson(
                    exchange,
                    200,
                    response
            );

        }

    }


    // =========================================================
    // Store Handler
    // =========================================================

    private static class StoreHandler
            extends BaseHandler {


        @Override
        protected void handleRequest(
                HttpExchange exchange
        ) throws IOException {

            String method =
                    exchange
                            .getRequestMethod()
                            .toUpperCase();


            if (
                    !"GET".equals(method)
                    &&
                    !"POST".equals(method)
            ) {

                sendJson(
                        exchange,
                        405,
                        jsonError(
                                "هذه العملية غير مسموحة."
                        )
                );

                return;

            }


            /*
             * GET
             *
             * يمكن استخدامه مستقبلاً لجلب
             * بيانات عامة للمحل من Backend.
             */
            if (
                    "GET".equals(method)
            ) {

                String response =
                        "{"
                        + "\"success\":true,"
                        + "\"message\":\"Store endpoint is ready\","
                        + "\"source\":\"Firebase\""
                        + "}";


                sendJson(
                        exchange,
                        200,
                        response
                );


                return;

            }


            /*
             * POST
             *
             * نستقبل JSON من الواجهة.
             */
            String body =
                    readBody(
                            exchange
                    );


            if (
                    body == null
                    ||
                    body.isBlank()
            ) {

                sendJson(
                        exchange,
                        400,
                        jsonError(
                                "بيانات الطلب فارغة."
                        )
                );

                return;

            }


            /*
             * في المشروع النهائي يتم تمرير البيانات
             * إلى طبقة Firestore أو Apps Script
             * حسب العملية.
             */

            String response =
                    "{"
                    + "\"success\":true,"
                    + "\"message\":\"Store request received\","
                    + "\"length\":"
                    + body.length()
                    + "}";


            sendJson(
                    exchange,
                    200,
                    response
            );

        }

    }


    // =========================================================
    // Google Apps Script Sync
    // =========================================================

    private static class SyncHandler
            extends BaseHandler {


        @Override
        protected void handleRequest(
                HttpExchange exchange
        ) throws Exception {


            /*
             * نسمح بـPOST فقط للمزامنة.
             */

            if (
                    !"POST".equalsIgnoreCase(
                            exchange
                                    .getRequestMethod()
                    )
            ) {

                sendJson(
                        exchange,
                        405,
                        jsonError(
                                "استخدم POST."
                        )
                );

                return;

            }


            if (
                    !isAuthorized(
                            exchange
                    )
            ) {

                sendJson(
                        exchange,
                        401,
                        jsonError(
                                "غير مصرح لهذا الطلب."
                        )
                );

                return;

            }


            String body =
                    readBody(
                            exchange
                    );


            if (
                    body == null
                    ||
                    body.isBlank()
            ) {

                sendJson(
                        exchange,
                        400,
                        jsonError(
                                "لا توجد بيانات للمزامنة."
                        )
                );

                return;

            }


            String result =
                    postToAppsScript(
                            body
                    );


            sendJson(
                    exchange,
                    200,
                    result
            );

        }

    }


    // =========================================================
    // Apps Script Proxy
    // =========================================================

    private static class AppsScriptHandler
            extends BaseHandler {


        @Override
        protected void handleRequest(
                HttpExchange exchange
        ) throws Exception {


            String method =
                    exchange
                            .getRequestMethod()
                            .toUpperCase();


            if (
                    !"POST".equals(method)
            ) {

                sendJson(
                        exchange,
                        405,
                        jsonError(
                                "استخدم POST."
                        )
                );

                return;

            }


            if (
                    !isAuthorized(
                            exchange
                    )
            ) {

                sendJson(
                        exchange,
                        401,
                        jsonError(
                                "غير مصرح."
                        )
                );

                return;

            }


            String body =
                    readBody(
                            exchange
                    );


            if (
                    body == null
                    ||
                    body.isBlank()
            ) {

                sendJson(
                        exchange,
                        400,
                        jsonError(
                                "البيانات فارغة."
                        )
                );

                return;

            }


            String result =
                    postToAppsScript(
                            body
                    );


            sendJson(
                    exchange,
                    200,
                    result
            );

        }

    }


    // =========================================================
    // Authorization
    // =========================================================

    private static boolean isAuthorized(
            HttpExchange exchange
    ) {

        /*
         * لو لم يتم تحديد API Secret:
         *
         * يسمح حاليًا بالطلب.
         *
         * في Production نضع:
         *
         * SARAH_API_SECRET
         *
         * في Environment.
         */

        if (
                API_SECRET == null
                ||
                API_SECRET.isBlank()
        ) {

            return true;

        }


        String supplied =
                exchange
                        .getRequestHeaders()
                        .getFirst(
                                "X-API-Key"
                        );


        if (
                supplied == null
                ||
                supplied.isBlank()
        ) {

            return false;

        }


        return API_SECRET.equals(
                supplied
        );

    }


    // =========================================================
    // Apps Script Request
    // =========================================================

    private static String postToAppsScript(
            String body
    ) throws Exception {


        HttpRequest request =
                HttpRequest.newBuilder()
                        .uri(
                                URI.create(
                                        APPS_SCRIPT_URL
                                )
                        )
                        .timeout(
                                Duration.ofSeconds(
                                        REQUEST_TIMEOUT_SECONDS
                                )
                        )
                        .header(
                                "Content-Type",
                                "application/json"
                        )
                        .POST(
                                HttpRequest.BodyPublishers
                                        .ofString(
                                                body,
                                                StandardCharsets.UTF_8
                                        )
                        )
                        .build();


        HttpResponse<String> response =
                HTTP_CLIENT.send(
                        request,
                        HttpResponse.BodyHandlers.ofString(
                                StandardCharsets.UTF_8
                        )
                );


        int status =
                response.statusCode();


        String responseBody =
                response.body();


        if (
                status < 200
                ||
                status >= 300
        ) {

            return "{"
                    + "\"success\":false,"
                    + "\"status\":"
                    + status
                    + ","
                    + "\"message\":\"Apps Script request failed\""
                    + "}";

        }


        return "{"
                + "\"success\":true,"
                + "\"status\":"
                + status
                + ","
                + "\"data\":"
                + quote(
                        responseBody
                )
                + "}";

    }


    // =========================================================
    // Request Body
    // =========================================================

    private static String readBody(
            HttpExchange exchange
    ) throws IOException {


        try (
                InputStream input =
                        exchange
                                .getRequestBody()
        ) {

            byte[] bytes =
                    input.readAllBytes();


            return new String(
                    bytes,
                    StandardCharsets.UTF_8
            );

        }

    }


    // =========================================================
    // Response
    // =========================================================

    private static void sendJson(
            HttpExchange exchange,
            int status,
            String json
    ) throws IOException {


        byte[] bytes =
                json.getBytes(
                        StandardCharsets.UTF_8
                );


        exchange.sendResponseHeaders(
                status,
                bytes.length
        );


        try (
                OutputStream output =
                        exchange.getResponseBody()
        ) {

            output.write(
                    bytes
            );

        }

    }


    private static void sendEmpty(
            HttpExchange exchange,
            int status
    ) throws IOException {

        exchange.sendResponseHeaders(
                status,
                -1
        );

    }


    // =========================================================
    // JSON Helpers
    // =========================================================

    private static String quote(
            String value
    ) {

        if (value == null) {
            return "\"\"";
        }


        return "\""
                + escapeJson(
                        value
                )
                + "\"";

    }


    private static String escapeJson(
            String value
    ) {

        return value
                .replace(
                        "\\",
                        "\\\\"
                )
                .replace(
                        "\"",
                        "\\\""
                )
                .replace(
                        "\n",
                        "\\n"
                )
                .replace(
                        "\r",
                        "\\r"
                )
                .replace(
                        "\t",
                        "\\t"
                );

    }


    private static String jsonError(
            String message
    ) {

        return "{"
                + "\"success\":false,"
                + "\"message\":"
                + quote(message)
                + "}";

    }

}