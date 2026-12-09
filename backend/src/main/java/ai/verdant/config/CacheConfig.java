package ai.verdant.config;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;

import ai.verdant.search.Evidence;

import java.util.List;

/**
 * Cachés en memoria. Evitan repetir consultas a fuentes externas cuando ya existe
 * un resultado válido y guardan temporalmente la foto principal para el PDF.
 */
@Configuration
public class CacheConfig {

    /** Respuestas de fuentes externas por consulta normalizada. */
    @Bean
    public Cache<String, List<Evidence>> externalSearchCache() {
        return Caffeine.newBuilder().maximumSize(2_000).expireAfterWrite(Duration.ofDays(7)).build();
    }

    /** Fotografía principal (ya redimensionada) solo para el PDF; nunca se escribe en disco. */
    @Bean
    public Cache<String, byte[]> photoCache(VerdantProperties props) {
        return Caffeine.newBuilder()
                .maximumSize(200)
                .expireAfterWrite(Duration.ofMinutes(props.upload().photoRetentionMinutes()))
                .build();
    }
}
