package com.juliano.sombras;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.options.controls.KeyBindsScreen;
import net.minecraft.network.chat.Component;

public class MenuSombras extends Screen {
    private final String json;
    private final JsonArray lista;
    int pagina;
    private EditBox nome;

    public MenuSombras(String json, int pagina) {
        super(Component.literal("Extração de Sombras"));
        this.json = json;
        this.lista = JsonParser.parseString(json).getAsJsonArray();
        this.pagina = pagina;
    }

    @Override
    protected void init() {
        int x = width / 2 - 155;
        nome = new EditBox(font, x, 30, 310, 18, Component.literal("Nome"));
        nome.setHint(Component.literal("Escreva um nome e clique em Nomear"));
        nome.setMaxLength(24);
        addRenderableWidget(nome);

        for (int i = 0; i < 5 && pagina * 5 + i < lista.size(); i++) {
            JsonObject s = lista.get(pagina * 5 + i).getAsJsonObject();
            int id = s.get("id").getAsInt();
            int y = 54 + i * 22;
            botao(s.get("nome").getAsString(), x, y, 130, () -> {});
            botao(s.get("fora").getAsBoolean() ? "Guardar" : "Invocar", x + 132, y, 58, () -> comando("invocar " + id));
            botao(s.get("atacando").getAsBoolean() ? "Ataque" : "Seguir", x + 192, y, 56, () -> comando("modo " + id));
            botao("Nomear", x + 250, y, 60, () -> {
                if (!nome.getValue().isBlank()) comando("nome " + id + " " + nome.getValue());
            });
        }

        botao("<", x, 168, 30, () -> { if (pagina > 0) { pagina--; rebuildWidgets(); } });
        botao(">", x + 280, 168, 30, () -> { if ((pagina + 1) * 5 < lista.size()) { pagina++; rebuildWidgets(); } });
        botao("Todas: atacar", x + 34, 168, 80, () -> comando("atacar"));
        botao("Todas: seguir", x + 116, 168, 80, () -> comando("seguir"));
        boolean algumaFora = false;
        for (var item : lista) if (item.getAsJsonObject().get("fora").getAsBoolean()) algumaFora = true;
        String acaoTodas = algumaFora ? "dispensar" : "invocar_todas";
        botao(algumaFora ? "Dispensar" : "Invocar todas", x + 198, 168, 80, () -> comando(acaoTodas));
        botao("Mudar teclas", x + 95, 192, 120,
                () -> minecraft.setScreen(new KeyBindsScreen(this, minecraft.options)));
    }

    private void botao(String texto, int x, int y, int largura, Runnable acao) {
        addRenderableWidget(Button.builder(Component.literal(texto), b -> acao.run()).bounds(x, y, largura, 20).build());
    }

    private void comando(String c) {
        minecraft.player.connection.sendCommand("sombra " + c);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        super.render(g, mouseX, mouseY, delta);
        g.drawCenteredString(font, title, width / 2, 12, 0x9D6CFF);
    }

    @Override
    public boolean isPauseScreen() { return false; }
}
