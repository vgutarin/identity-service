package vg.identity.frontend.vaadin.config;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "spring.datasource.url=jdbc:h2:mem:fe-public-styles;DB_CLOSE_DELAY=-1;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "server.servlet.context-path=/fixture",
        "vaadin.productionMode=true"
})
@ActiveProfiles("test")
class PublicStylesheetIntegrationTest {
    @LocalServerPort
    private int port;

    @Test
    void loadStylesheet_whenRequestedAnonymouslyUnderAContextPath_servesImportedThemeAsCss() throws Exception {
        var client = HttpClient.newHttpClient();
        var stylesheet = URI.create("http://localhost:" + port + "/fixture/styles.css?theme-check=1");
        var css = readCss(client, stylesheet);
        var theme = stylesheet.resolve("./public/css/ui-theme.css");
        assertThat(readCss(client, theme)).contains("--ui-page-gutter:", "--ui-panel-radius:");
        // Vaadin can inline the import when it prepares a production bundle.
        assertThat(css).satisfiesAnyOf(
                linked -> assertThat(linked).contains("@import url(\"./public/css/ui-theme.css\");"),
                bundled -> assertThat(bundled).contains("--ui-page-gutter:", "--ui-panel-radius:"));
    }

    private static String readCss(HttpClient client, URI uri) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(uri).GET().build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as("GET %s", uri).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(
                contentType -> assertThat(contentType).startsWith("text/css"));
        return response.body();
    }
}
