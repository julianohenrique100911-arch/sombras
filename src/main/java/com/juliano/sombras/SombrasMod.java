package com.juliano.sombras;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.storage.LevelResource;

import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

public class SombrasMod implements ModInitializer {
    private static final String TAG = "sombra";
    private static final Gson GSON = new Gson();

    private static class Corpo {
        String tipo;
        float vida;
        int tentativas = 3;
        long expira;
    }

    private final List<Sombra> sombras = new ArrayList<>();
    private final Map<UUID, Corpo> corpos = new HashMap<>();
    private final List<Entity> aConferir = new ArrayList<>();
    private Config config;
    private int relogio;

    @Override
    public void onInitialize() {
        PayloadTypeRegistry.playS2C().register(Lista.TIPO, Lista.CODEC);
        ServerLifecycleEvents.SERVER_STARTED.register(this::carregar);
        ServerLifecycleEvents.SERVER_STOPPING.register(this::salvar);
        ServerEntityEvents.ENTITY_LOAD.register((e, mundo) -> {
            if (e.getTags().contains(TAG)) aConferir.add(e);
        });

        // Guarda o último mob que você (ou sua sombra) matou
        ServerLivingEntityEvents.AFTER_DEATH.register((morto, fonte) -> {
            if (!(morto instanceof Mob mob) || mob.getTags().contains(TAG)) return;
            Entity autor = fonte.getEntity();
            UUID dono = null;
            if (autor instanceof ServerPlayer p) dono = p.getUUID();
            else if (autor != null) {
                Sombra s = porEntidade(autor.getUUID());
                if (s != null) dono = s.dono;
            }
            if (dono == null) return;
            Corpo c = new Corpo();
            c.tipo = EntityType.getKey(mob.getType()).toString();
            c.vida = mob.getMaxHealth();
            c.expira = mob.level().getGameTime() + 600; // 30 segundos
            corpos.put(dono, c);
            ServerPlayer p = mob.getServer().getPlayerList().getPlayer(dono);
            if (p != null) p.displayClientMessage(Component.literal("§5Aperte R para extrair a sombra"), true);
        });

        // Você e suas sombras não se machucam
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((alvo, fonte, dano) -> {
            Entity autor = fonte.getEntity();
            if (autor == null) return true;
            Sombra a = porEntidade(autor.getUUID());
            Sombra v = porEntidade(alvo.getUUID());
            if (a != null && (alvo.getUUID().equals(a.dono) || (v != null && v.dono.equals(a.dono)))) return false;
            return v == null || !autor.getUUID().equals(v.dono);
        });

        // Botão direito na sua sombra para montar (sem sela)
        UseEntityCallback.EVENT.register((jogador, mundo, mao, alvo, toque) -> {
            if (mao != InteractionHand.MAIN_HAND || jogador.isShiftKeyDown() || alvo.getTeam() == null
                    || !alvo.getTeam().getName().equals("sombras")) return InteractionResult.PASS;
            if (!mundo.isClientSide) {
                Sombra s = porEntidade(alvo.getUUID());
                if (s != null && s.dono.equals(jogador.getUUID())) jogador.startRiding(alvo, true);
            }
            return InteractionResult.SUCCESS;
        });

        ServerTickEvents.END_SERVER_TICK.register(this::atualizar);
        registrarComandos();
    }

    private Sombra porEntidade(UUID id) {
        for (Sombra s : sombras) if (id.equals(s.entidade)) return s;
        return null;
    }

    private Entity achar(MinecraftServer server, UUID id) {
        if (id == null) return null;
        for (ServerLevel mundo : server.getAllLevels()) {
            Entity e = mundo.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    private void atualizar(MinecraftServer server) {
        // Remove cópias antigas de sombras que já foram guardadas
        for (Entity e : aConferir) if (porEntidade(e.getUUID()) == null) e.discard();
        aConferir.clear();

        montaria(server); // todo tick, para andar liso

        if (++relogio % 5 != 0) return; // 4 vezes por segundo, para ficar leve

        for (Sombra s : sombras) {
            ServerPlayer dono = server.getPlayerList().getPlayer(s.dono);
            if (dono == null || !(achar(server, s.entidade) instanceof Mob mob)) continue;
            if (!mob.isAlive()) { s.entidade = null; continue; }

            if (dono.getVehicle() == mob) continue; // montado

            if (mob.level() != dono.level()) { // mudou de dimensão: guarda
                mob.discard();
                s.entidade = null;
                continue;
            }
            if (mob.distanceToSqr(dono) > 24 * 24) {
                mob.setTarget(null);
                mob.teleportTo(dono.getX(), dono.getY(), dono.getZ());
                continue;
            }

            LivingEntity alvo = null;
            if (s.atacando) {
                double melhor = Double.MAX_VALUE;
                for (Mob outro : dono.serverLevel().getEntitiesOfClass(Mob.class, dono.getBoundingBox().inflate(10),
                        m -> m instanceof Enemy && m.isAlive() && !m.getTags().contains(TAG))) {
                    double d = mob.distanceToSqr(outro);
                    if (d < melhor) { melhor = d; alvo = outro; }
                }
            }
            mob.setTarget(alvo);
            if (mob instanceof Warden warden) { // o Warden usa outro tipo de "cérebro"
                warden.getBrain().setMemoryWithExpiry(MemoryModuleType.DIG_COOLDOWN, Unit.INSTANCE, 1200L);
                if (alvo != null) warden.setAttackTarget(alvo);
                else warden.getBrain().eraseMemory(MemoryModuleType.ATTACK_TARGET);
            }
            if (alvo != null) mob.getNavigation().moveTo(alvo, 1.2);
            else if (mob.distanceToSqr(dono) > 16) mob.getNavigation().moveTo(dono, 1.2);
            else mob.getNavigation().stop();
        }
    }

    /** Move a sombra em que você está montado. A velocidade depende do mob. */
    private void montaria(MinecraftServer server) {
        for (Sombra s : sombras) {
            ServerPlayer p = server.getPlayerList().getPlayer(s.dono);
            if (p == null || !(p.getVehicle() instanceof Mob mob) || !mob.getUUID().equals(s.entidade)) continue;
            mob.setTarget(null);
            mob.getNavigation().stop();
            mob.setYRot(p.getYRot());
            mob.setYBodyRot(p.getYRot());
            mob.setYHeadRot(p.getYRot());

            Vec3 entrada = new Vec3(p.xxa, 0, p.zza);
            if (entrada.lengthSqr() < 0.01) continue;
            double velocidade = mob.getAttributeValue(Attributes.MOVEMENT_SPEED) * 1.5;
            Vec3 passo = entrada.normalize().scale(velocidade).yRot((float) -Math.toRadians(p.getYRot()));
            mob.move(MoverType.SELF, passo);
            if (mob.horizontalCollision && mob.onGround()) { // pula o bloco
                mob.setDeltaMovement(mob.getDeltaMovement().x, 0.5, mob.getDeltaMovement().z);
            }
        }
    }

    private void invocar(ServerPlayer p, Sombra s) {
        if (s.entidade != null && achar(p.server, s.entidade) != null) return;
        long ativas = sombras.stream()
                .filter(x -> x != s && x.dono.equals(s.dono) && achar(p.server, x.entidade) != null).count();
        if (ativas >= config.maxInvocadas) { avisar(p, "Limite de sombras invocadas atingido."); return; }

        EntityType<?> tipo = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(s.tipo));
        ServerLevel mundo = p.serverLevel();
        if (!(tipo.create(mundo) instanceof Mob mob)) return;
        mob.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), 0);
        mob.finalizeSpawn(mundo, mundo.getCurrentDifficultyAt(p.blockPosition()), MobSpawnType.MOB_SUMMONED, null);
        mob.addTag(TAG);
        mob.setPersistenceRequired();
        mob.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, -1, 0, false, false));
        nomear(mob, s);
        s.entidade = mob.getUUID(); // antes de adicionar ao mundo
        mundo.addFreshEntity(mob);

        // O time avisa o seu jogo de que este mob é uma sombra
        var placar = p.server.getScoreboard();
        var time = placar.getPlayerTeam("sombras");
        if (time == null) time = placar.addPlayerTeam("sombras");
        placar.addPlayerToTeam(mob.getScoreboardName(), time);
    }

    private void nomear(Entity e, Sombra s) {
        e.setCustomName(s.nome.isEmpty() ? null : Component.literal("§5" + s.nome));
        e.setCustomNameVisible(!s.nome.isEmpty());
    }

    private void guardar(MinecraftServer server, Sombra s) {
        Entity e = achar(server, s.entidade);
        if (e != null) e.discard();
        s.entidade = null;
    }

    private void extrair(ServerPlayer p) {
        Corpo c = corpos.get(p.getUUID());
        if (c == null || p.level().getGameTime() > c.expira) { avisar(p, "Nenhuma sombra para extrair."); return; }
        if (c.tipo.equals("minecraft:ender_dragon") || c.tipo.equals("minecraft:wither")) {
            avisar(p, "Esse chefe ainda não é suportado."); return;
        }
        c.tentativas--;
        if (p.getRandom().nextDouble() < config.chance(c.tipo, c.vida)) {
            Sombra s = new Sombra();
            s.id = sombras.stream().mapToInt(x -> x.id).max().orElse(0) + 1;
            s.dono = p.getUUID();
            s.tipo = c.tipo;
            sombras.add(s);
            corpos.remove(p.getUUID());
            invocar(p, s);
            avisar(p, "§5ERGA-SE! Sombra extraída. Abra o menu para dar um nome.");
        } else if (c.tentativas <= 0) {
            corpos.remove(p.getUUID());
            avisar(p, "A sombra se desfez.");
        } else {
            avisar(p, "Falhou. Tentativas restantes: " + c.tentativas);
        }
    }

    private void avisar(ServerPlayer p, String texto) {
        p.displayClientMessage(Component.literal(texto), true);
    }

    private void enviarLista(ServerPlayer p) {
        List<Map<String, Object>> lista = new ArrayList<>();
        for (Sombra s : sombras) {
            if (!s.dono.equals(p.getUUID())) continue;
            String tipo = BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(s.tipo)).getDescription().getString();
            lista.add(Map.of("id", s.id,
                    "nome", s.nome.isEmpty() ? tipo : s.nome + " (" + tipo + ")",
                    "atacando", s.atacando,
                    "fora", achar(p.server, s.entidade) != null));
        }
        ServerPlayNetworking.send(p, new Lista(GSON.toJson(lista)));
    }

    private interface Acao { void fazer(ServerPlayer p, Sombra s); }

    private int em(CommandSourceStack fonte, int id, Acao acao) throws CommandSyntaxException {
        ServerPlayer p = fonte.getPlayerOrException();
        for (Sombra s : sombras) if (s.id == id && s.dono.equals(p.getUUID())) acao.fazer(p, s);
        enviarLista(p);
        return 1;
    }

    private int todas(CommandSourceStack fonte, Acao acao) throws CommandSyntaxException {
        ServerPlayer p = fonte.getPlayerOrException();
        for (Sombra s : sombras) if (s.dono.equals(p.getUUID())) acao.fazer(p, s);
        enviarLista(p);
        return 1;
    }

    private void registrarComandos() {
        CommandRegistrationCallback.EVENT.register((d, acesso, ambiente) -> d.register(Commands.literal("sombra")
            .then(Commands.literal("menu").executes(c -> { enviarLista(c.getSource().getPlayerOrException()); return 1; }))
            .then(Commands.literal("extrair").executes(c -> { extrair(c.getSource().getPlayerOrException()); return 1; }))
            .then(Commands.literal("dispensar").executes(c -> todas(c.getSource(), (p, s) -> guardar(p.server, s))))
            .then(Commands.literal("invocar_todas").executes(c -> todas(c.getSource(), (p, s) -> invocar(p, s))))
            .then(Commands.literal("atacar").executes(c -> todas(c.getSource(), (p, s) -> s.atacando = true)))
            .then(Commands.literal("seguir").executes(c -> todas(c.getSource(), (p, s) -> s.atacando = false)))
            .then(Commands.literal("invocar").then(Commands.argument("id", IntegerArgumentType.integer())
                .executes(c -> em(c.getSource(), IntegerArgumentType.getInteger(c, "id"), (p, s) -> {
                    if (achar(p.server, s.entidade) != null) guardar(p.server, s); else invocar(p, s);
                }))))
            .then(Commands.literal("modo").then(Commands.argument("id", IntegerArgumentType.integer())
                .executes(c -> em(c.getSource(), IntegerArgumentType.getInteger(c, "id"), (p, s) -> s.atacando = !s.atacando))))
            .then(Commands.literal("nome").then(Commands.argument("id", IntegerArgumentType.integer())
                .then(Commands.argument("texto", StringArgumentType.greedyString())
                    .executes(c -> em(c.getSource(), IntegerArgumentType.getInteger(c, "id"), (p, s) -> {
                        s.nome = StringArgumentType.getString(c, "texto").trim();
                        Entity e = achar(p.server, s.entidade);
                        if (e != null) nomear(e, s);
                    })))))));
    }

    private Path arquivo(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("sombras.json");
    }

    private void carregar(MinecraftServer server) {
        config = Config.carregar();
        sombras.clear();
        corpos.clear();
        try {
            if (Files.exists(arquivo(server))) {
                List<Sombra> salvas = GSON.fromJson(Files.readString(arquivo(server)),
                        new TypeToken<List<Sombra>>() {}.getType());
                if (salvas != null) sombras.addAll(salvas);
            }
        } catch (Exception e) {
            System.err.println("[Sombras] erro ao carregar: " + e);
        }
    }

    private void salvar(MinecraftServer server) {
        try {
            Files.writeString(arquivo(server), GSON.toJson(sombras));
        } catch (Exception e) {
            System.err.println("[Sombras] erro ao salvar: " + e);
        }
    }
}
