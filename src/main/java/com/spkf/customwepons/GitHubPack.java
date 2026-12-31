package com.spkf.customwepons;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;

/** Vê se o zip que está no GitHub é o mesmo que este server gerou, antes de mandar os jogadores para lá. */
final class GitHubPack {

    enum Estado {
        POR_VER(""),
        IGUAL(""),
        /** O link abre, mas o zip de lá é outro. */
        DIFERENTE("o zip no GitHub não é igual às armas deste server. Mete lá o ficheiro plugins/CustomWepons/CustomWeponsPack.zip"),
        /** 404: num repositório privado é o que qualquer pessoa recebe. */
        FECHADO("o GitHub responde 404. O repositório está privado (tem de ser público) ou o ficheiro não está lá"),
        SEM_RESPOSTA("o server não conseguiu falar com o GitHub");

        final String explicacao;

        Estado(String explicacao) {
            this.explicacao = explicacao;
        }
    }

    private static final int MAXIMO = 64 * 1024 * 1024;

    private GitHubPack() {}

    /** Bloqueia até 30 segundos: nunca chamar na thread principal. */
    static Estado verificar(String url, byte[] sha1) {
        try (HttpClient cliente = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(10)).build()) {
            HttpRequest pedido = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).build();
            HttpResponse<InputStream> resposta = cliente.send(pedido, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream corpo = resposta.body()) {
                return comparar(resposta.statusCode(), corpo.readNBytes(MAXIMO), sha1);
            }
        } catch (IOException | IllegalArgumentException e) {
            return Estado.SEM_RESPOSTA;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Estado.SEM_RESPOSTA;
        }
    }

    static Estado comparar(int codigo, byte[] corpo, byte[] sha1) {
        if (codigo == 404) return Estado.FECHADO;
        if (codigo != 200) return Estado.SEM_RESPOSTA;
        try {
            return MessageDigest.isEqual(MessageDigest.getInstance("SHA-1").digest(corpo), sha1) ? Estado.IGUAL : Estado.DIFERENTE;
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
