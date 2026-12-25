package com.juliano.sombras;

import java.util.UUID;

/** Os dados de uma sombra do seu exército. */
public class Sombra {
    public int id;
    public UUID dono;
    public String tipo;
    public String nome = "";
    public boolean atacando = true;
    public UUID entidade; // null = guardada
}
