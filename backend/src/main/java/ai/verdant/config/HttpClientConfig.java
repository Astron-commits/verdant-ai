package ai.verdant.config;

import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * Fábrica de clientes HTTP con límites de tiempo. Respeta el proxy del sistema
 * (propiedades https.proxyHost / https.proxyPort) si existe.
 */
@Configuration
public class HttpClientConfig {

    @Bean
    public HttpClient jdkHttpClient() {
        return HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .proxy(ProxySelector.getDefault())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
    }

    @Bean
    public RestClientFactory restClientFactory(HttpClient httpClient) {
        return (baseUrl, readTimeout) -> {
            JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
            factory.setReadTimeout(readTimeout);
            return RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
        };
    }

    @FunctionalInterface
    public interface RestClientFactory {
        RestClient create(String baseUrl, Duration readTimeout);
    }
}
