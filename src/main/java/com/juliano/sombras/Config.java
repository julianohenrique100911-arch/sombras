package com.juliano.sombras;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Arquivo config/sombras.json: pode editar as chances (0.8 = 80%). */
public class Config {
    public int maxInvocadas = 8;
    public Map<String, Double> chances = new LinkedHashMap<>();

    public static Config carregar() {
        Path arquivo = FabricLoader.getInstance().getConfigDir().resolve("sombras.json");
        Gson gson = new GsonBuilder().setPrettyPrinting().create();
        try {
            if (Files.exists(arquivo)) return gson.fromJson(Files.readString(arquivo), Config.class);
            Config c = new Config();
            c.chances.put("minecraft:zombie", 0.85);
            c.chances.put("minecraft:skeleton", 0.80);
            c.chances.put("minecraft:iron_golem", 0.70);
            c.chances.put("minecraft:enderman", 0.45);
            c.chances.put("minecraft:warden", 0.08);
            c.chances.put("minecraft:wither", 0.08);
            c.chances.put("minecraft:ender_dragon", 0.05);
            Files.writeString(arquivo, gson.toJson(c));
            return c;
        } catch (Exception e) {
            System.err.println("[Sombras] erro na config: " + e);
            return new Config();
        }
    }

    public double chance(String tipo, float vidaMaxima) {
        Double c = chances.get(tipo);
        if (c != null) return c;
        if (vidaMaxima <= 20) return 0.80;
        if (vidaMaxima <= 50) return 0.55;
        if (vidaMaxima <= 100) return 0.35;
        return 0.15;
    }
}
