package com.testmod;

import java.util.Locale;

public enum Style {
    MACE, SWORD, AXE, SPEAR, SPEARMACE, CART, BOW;

    String tag() {
        return "testmod_" + name().toLowerCase(Locale.ROOT);
    }
}
