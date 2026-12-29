package com.arcanegrimoires.duel;

/** Whoever fights with the strokes of {@link DuelMagic}: the client drops what it had announced when it falls or staggers. */
public interface Duelist {
    Act act();
    float actAge(float partial);
}
