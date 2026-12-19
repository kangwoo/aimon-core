package at.aimon.core.llms.openai;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.openai.core.RequestOptions;
import com.openai.core.Timeout;
import com.openai.core.http.HttpMethod;
import com.openai.core.http.HttpRequest;
import com.openai.core.http.HttpResponse;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * The transport's redirect handling over real sockets: a redirect to another origin (here another port) must not
 * carry the credential headers, and a redirect within the origin must — the behaviour of the SDK's own adapter that
 * this transport replaces.
 */
@DisplayName("OpenAIAbortableHttpClient - credentials across a redirect")
class OpenAIAbortableHttpClientRedirectTest {

    private static final String API_KEY = "api-key";
    private static final String AUTHORIZATION = "Authorization";

    private final OpenAIAbortableHttpClient transport = new OpenAIAbortableHttpClient(Timeout.builder().build(),
            new OpenAIAbortRegistry());
    /** What each path received, keyed by "port/path": the credential headers as seen on arrival. */
    private final Map<String, String> received = new ConcurrentHashMap<>();
    private HttpServer origin;
    private HttpServer elsewhere;

    @BeforeEach
    void startServers() throws IOException {
        elsewhere = server();
        elsewhere.createContext("/target", exchange -> record(exchange, elsewhere));
        elsewhere.start();
        origin = server();
        origin.createContext("/cross", exchange -> redirect(exchange, url(elsewhere, "/target")));
        origin.createContext("/same", exchange -> redirect(exchange, url(origin, "/target")));
        origin.createContext("/target", exchange -> record(exchange, origin));
        origin.start();
    }

    @AfterEach
    void tearDown() {
        transport.close();
        origin.stop(0);
        elsewhere.stop(0);
    }

    @Test
    @DisplayName("a redirect to another origin drops api-key and Authorization")
    void crossOriginDropsCredentials() {
        send("/cross");

        assertThat(received).containsEntry(key(elsewhere), "api-key=null authorization=null");
    }

    @Test
    @DisplayName("a redirect within the origin keeps both")
    void sameOriginKeepsCredentials() {
        send("/same");

        assertThat(received).containsEntry(key(origin), "api-key=azure-key authorization=Bearer sk-test");
    }

    private void send(String path) {
        final HttpRequest request = HttpRequest.builder().method(HttpMethod.GET).baseUrl(url(origin, ""))
                .addPathSegment(path.substring(1)).putHeader(API_KEY, "azure-key")
                .putHeader(AUTHORIZATION, "Bearer sk-test").build();
        try (HttpResponse response = transport.execute(request, RequestOptions.none())) {
            assertThat(response.statusCode()).isEqualTo(200);
        }
    }

    private void record(HttpExchange exchange, HttpServer server) throws IOException {
        received.put(key(server), "api-key=" + exchange.getRequestHeaders().getFirst(API_KEY) + " authorization="
                + exchange.getRequestHeaders().getFirst(AUTHORIZATION));
        final byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
        exchange.sendResponseHeaders(200, body.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(body);
        }
    }

    private static void redirect(HttpExchange exchange, String location) throws IOException {
        exchange.getResponseHeaders().add("Location", location);
        exchange.sendResponseHeaders(307, -1);
        exchange.close();
    }

    private static HttpServer server() throws IOException {
        return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    private static String url(HttpServer server, String path) {
        return "http://127.0.0.1:" + server.getAddress().getPort() + path;
    }

    private static String key(HttpServer server) {
        return server.getAddress().getPort() + "/target";
    }
}
