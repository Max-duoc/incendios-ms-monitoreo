package cl.duoc.incendios.monitoreo.config;

import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** RestClient hacia ms-reportes y ms-usuarios: conexion 2 s, lectura 3 s. */
@Configuration
public class RestClientsConfig {

    @Bean
    public RestClient reportesRestClient(RestClient.Builder builder, @Value("${reportes.url}") String url) {
        return builder.baseUrl(url).requestFactory(factory()).build();
    }

    @Bean
    public RestClient usuariosRestClient(RestClient.Builder builder, @Value("${usuarios.url}") String url) {
        return builder.baseUrl(url).requestFactory(factory()).build();
    }

    private static JdkClientHttpRequestFactory factory() {
        HttpClient http = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(2))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(3));
        return factory;
    }
}
