package com.itsblyo.turnosalud.recordatorios;

import java.time.Duration;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.http.client.ClientHttpRequestFactorySettings;
import org.springframework.security.oauth2.client.AuthorizedClientServiceOAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Llama a Pacientes con un token propio del servicio, no con el de una persona. */
@Component
class ContactosHttp implements Contactos {

    private final RestClient web;
    private final OAuth2AuthorizedClientManager tokens;

    ContactosHttp(RestClient.Builder web, ClientRegistrationRepository registros, OAuth2AuthorizedClientService clientes,
                  @Value("${turnosalud.pacientes}") String url) {
        this.tokens = new AuthorizedClientServiceOAuth2AuthorizedClientManager(registros, clientes);
        var limites = ClientHttpRequestFactorySettings.defaults().withConnectTimeout(Duration.ofSeconds(2))
                .withReadTimeout(Duration.ofSeconds(5));
        this.web = web.baseUrl(url).requestFactory(ClientHttpRequestFactoryBuilder.jdk().build(limites)).build();
    }

    @Override
    public Optional<Contacto> buscar(String pacienteId) {
        var cliente = tokens.authorize(OAuth2AuthorizeRequest.withClientRegistrationId("pacientes")
                .principal("recordatorios").build());
        if (cliente == null) {
            throw new IllegalStateException("Keycloak no entregó un token");
        }
        try {
            return Optional.ofNullable(web.get().uri("/api/pacientes/{id}/contacto", pacienteId)
                    .headers(h -> h.setBearerAuth(cliente.getAccessToken().getTokenValue()))
                    .retrieve().body(Contacto.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        }
    }
}
