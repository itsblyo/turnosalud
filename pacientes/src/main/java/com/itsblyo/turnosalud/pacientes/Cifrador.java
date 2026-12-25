package com.itsblyo.turnosalud.pacientes;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.Assert;

/**
 * AES-256-GCM: además de ocultar el dato, detecta si alguien lo alteró.
 *
 * <p>El contexto (paciente y campo) queda atado al cifrado. Copiar el correo cifrado de una
 * persona en la fila de otra no funciona.
 */
@Component
class Cifrador {

    private static final int NONCE = 12;
    private static final int ETIQUETA_BITS = 128;

    private final SecretKeySpec clave;
    private final SecureRandom azar = new SecureRandom();

    Cifrador(@Value("${turnosalud.clave-cifrado}") String base64) {
        byte[] bytes = Base64.getDecoder().decode(base64);
        Assert.isTrue(bytes.length == 32, "CLAVE_CIFRADO debe tener 32 bytes en Base64");
        this.clave = new SecretKeySpec(bytes, "AES");
    }

    byte[] cifrar(String texto, String contexto) {
        byte[] nonce = new byte[NONCE];
        azar.nextBytes(nonce);
        byte[] cifrado = operar(Cipher.ENCRYPT_MODE, nonce, texto.getBytes(StandardCharsets.UTF_8), contexto);
        return ByteBuffer.allocate(NONCE + cifrado.length).put(nonce).put(cifrado).array();
    }

    String descifrar(byte[] guardado, String contexto) {
        var datos = ByteBuffer.wrap(guardado);
        byte[] nonce = new byte[NONCE];
        datos.get(nonce);
        byte[] cifrado = new byte[datos.remaining()];
        datos.get(cifrado);
        return new String(operar(Cipher.DECRYPT_MODE, nonce, cifrado, contexto), StandardCharsets.UTF_8);
    }

    private byte[] operar(int modo, byte[] nonce, byte[] datos, String contexto) {
        try {
            var aes = Cipher.getInstance("AES/GCM/NoPadding");
            aes.init(modo, clave, new GCMParameterSpec(ETIQUETA_BITS, nonce));
            aes.updateAAD(contexto.getBytes(StandardCharsets.UTF_8));
            return aes.doFinal(datos);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo procesar un dato cifrado", e);
        }
    }
}
