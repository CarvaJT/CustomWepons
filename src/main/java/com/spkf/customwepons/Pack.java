package com.spkf.customwepons;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Resource pack gerado a partir das armas. Armas iguais dao sempre o mesmo zip e o mesmo hash. */
public record Pack(byte[] zip, byte[] sha1) {

    public static final String NAMESPACE = "customwepons";

    public String hashHex() {
        return HexFormat.of().formatHex(sha1);
    }

    /** modelo.json e textura.png de uma arma. */
    public record Fonte(Path modelo, Path textura) {}

    public static Pack criar(Map<String, Fonte> armas) throws IOException {
        Map<String, byte[]> ficheiros = new TreeMap<>();
        ficheiros.put("pack.mcmeta", utf8(mcmeta()));
        String raiz = "assets/" + NAMESPACE + "/";
        for (Map.Entry<String, Fonte> e : armas.entrySet()) {
            String id = e.getKey();
            String ref = NAMESPACE + ":item/" + id;

            JsonObject tipo = new JsonObject();
            tipo.addProperty("type", "minecraft:model");
            tipo.addProperty("model", ref);
            JsonObject item = new JsonObject();
            item.add("model", tipo);

            ficheiros.put(raiz + "items/" + id + ".json", utf8(item));
            ficheiros.put(raiz + "models/item/" + id + ".json", utf8(modelo(id, e.getValue().modelo(), ref)));
            ficheiros.put(raiz + "textures/item/" + id + ".png", Files.readAllBytes(e.getValue().textura()));
        }

        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(saida)) {
            for (Map.Entry<String, byte[]> f : ficheiros.entrySet()) {
                ZipEntry entrada = new ZipEntry(f.getKey());
                entrada.setTimeLocal(java.time.LocalDateTime.of(2026, 1, 1, 0, 0)); // data fixa = hash estavel
                // Sem compressão: comprimir dá bytes diferentes consoante o Java e o sistema, e o hash
                // deixava de bater certo com o zip que está no GitHub.
                CRC32 crc = new CRC32();
                crc.update(f.getValue());
                entrada.setMethod(ZipEntry.STORED);
                entrada.setSize(f.getValue().length);
                entrada.setCrc(crc.getValue());
                zip.putNextEntry(entrada);
                zip.write(f.getValue());
                zip.closeEntry();
            }
        }
        byte[] bytes = saida.toByteArray();
        try {
            return new Pack(bytes, MessageDigest.getInstance("SHA-1").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** Aponta todas as texturas do modelo para a textura.png da arma, venha ele de onde vier. */
    private static JsonObject modelo(String id, Path ficheiro, String ref) throws IOException {
        JsonObject modelo;
        try {
            modelo = JsonParser.parseString(Files.readString(ficheiro)).getAsJsonObject();
        } catch (JsonParseException | IllegalStateException e) {
            throw new IOException("modelo.json inválido na arma '" + id + "': " + e.getMessage(), e);
        }
        JsonObject texturas = new JsonObject();
        texturas.addProperty("particle", ref);
        JsonElement antigas = modelo.get("textures");
        if (antigas != null && antigas.isJsonObject()) {
            for (String chave : antigas.getAsJsonObject().keySet()) texturas.addProperty(chave, ref);
        }
        modelo.add("textures", texturas);
        return modelo;
    }

    private static JsonObject mcmeta() {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", "CustomWepons");
        // 46 = 1.21.4, a primeira com modelos por item; 88 = 26.2; 97 = 26.3. A folga para cima serve as próximas.
        // Quem entra com versões até à 1.21.8 (ViaVersion) só lê os dois campos antigos.
        int min = 46;
        int max = 150;
        JsonArray antigos = new JsonArray();
        antigos.add(min);
        antigos.add(max);
        pack.addProperty("pack_format", min);
        pack.add("supported_formats", antigos);
        pack.addProperty("min_format", min);
        pack.addProperty("max_format", max);
        JsonObject raiz = new JsonObject();
        raiz.add("pack", pack);
        return raiz;
    }

    private static byte[] utf8(JsonObject json) {
        return json.toString().getBytes(StandardCharsets.UTF_8);
    }
}
