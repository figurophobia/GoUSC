package com.usc.boardgames.gousc.configuration;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import java.io.InputStream;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;

@Slf4j
@Configuration
public class AuthenticationConfiguration {
    // Keystore PKCS12 con la clave RSA de firma. Va fuera del repositorio: se configura
    // por entorno (KEYSTORE_LOCATION=file:/ruta/keys.p12, KEYSTORE_PASSWORD...)
    @Value("${keystore.location:}")
    private Resource ksLocation;
    @Value("${keystore.password:}")
    private String ksPassword;
    @Value("${keystore.private.password:}")
    private String keyPassword;
    @Value("${keystore.private.name:jwt}")
    private String keyName;

    /** BCrypt por defecto; el prefijo {id} del hash indica el algoritmo con el que se guardó. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public AuthenticationManager authenticationManager(UserDetailsService userDetailsService,
                                                       UserDetailsPasswordService passwordService,
                                                       PasswordEncoder passwordEncoder) {
        DaoAuthenticationProvider authenticationProvider = new DaoAuthenticationProvider(userDetailsService);
        authenticationProvider.setPasswordEncoder(passwordEncoder);
        // Re-cifra con BCrypt las contraseñas antiguas ({noop}) en cuanto el usuario hace login
        authenticationProvider.setUserDetailsPasswordService(passwordService);

        return new ProviderManager(authenticationProvider);
    }

    @Bean
    public JwtEncoder jwtEncoder(KeyPair keys) {
        return NimbusJwtEncoder.withKeyPair(
                (RSAPublicKey) keys.getPublic(), (RSAPrivateKey) keys.getPrivate()).build();
    }

    @Bean
    public JwtDecoder jwtDecoder(KeyPair keys) {
        var decoder = NimbusJwtDecoder.withPublicKey((RSAPublicKey) keys.getPublic()).build();
        var timestamps = new JwtTimestampValidator(Duration.ZERO);
        timestamps.setAllowEmptyExpiryClaim(false);
        decoder.setJwtValidator(timestamps);
        return decoder;
    }

    /**
     * Par de claves RSA con el que se firman (privada) y verifican (pública) los JWT.
     * Sin keystore configurado se genera uno en memoria: al reiniciar, los JWT antiguos
     * dejan de valer y el cliente los renueva con su refresh token (que está en la BD).
     */
    @Bean
    public KeyPair jwtSignatureKeys() throws NoSuchAlgorithmException {
        if (ksLocation == null || !ksLocation.exists()) {
            log.warn("Sin keystore de JWT (keystore.location): se genera un par RSA temporal en memoria");
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        }
        try (InputStream in = ksLocation.getInputStream()) {
            KeyStore ks = KeyStore.getInstance("PKCS12");
            ks.load(in, ksPassword.toCharArray());

            return new KeyPair(ks.getCertificate(keyName).getPublicKey(),
                    (PrivateKey) ks.getKey(keyName, keyPassword.toCharArray()));
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo cargar el keystore de JWT", e);
        }
    }
}
