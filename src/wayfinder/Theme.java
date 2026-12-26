package wayfinder;

/** Rendering reads this palette on the client thread. Game art keeps its original colors. */
enum Theme {
    CLASSIC("Classic",0x0d1723,0x152432,0x213747,0x305261,0x16473f,
        0x71f1c5,0xb6ffdc,0x71f1c5,0xffc57b,0xedfafb,0xa3b9c8),
    AMETHYST("Amethyst",0x141414,0x1e1e1e,0x282828,0x323232,0x37224d,
        0x913de2,0xa251ed,0xd8afff,0xfad700,0xffffff,0xbcbcbc),
    OBSIDIAN("Obsidian",0x13111e,0x211e2d,0x302b40,0x423650,0x482458,
        0x9020d4,0xb231f3,0xe4b5ff,0xffd05a,0xfffaff,0xc4bdd6);

    static Theme palette=OBSIDIAN;
    final String label;
    final int bg,panel,raised,hover,selected,primary,primaryHover,accent,gold,text,muted;
    Theme(String label,int bg,int panel,int raised,int hover,int selected,int primary,
          int primaryHover,int accent,int gold,int text,int muted){
        this.label=label;
        this.bg=opaque(bg);this.panel=opaque(panel);this.raised=opaque(raised);
        this.hover=opaque(hover);this.selected=opaque(selected);
        this.primary=opaque(primary);this.primaryHover=opaque(primaryHover);
        this.accent=opaque(accent);this.gold=opaque(gold);
        this.text=opaque(text);this.muted=opaque(muted);
    }
    private static int opaque(int rgb){return rgb|0xff000000;}
    int onPrimary(){return this==CLASSIC?bg:text;}
    // Preserve the layer's opacity when swapping background and overlay colors.
    int color(int classic,int amethyst){
        return this==CLASSIC?classic:(classic&0xff000000)|(amethyst&0xffffff);
    }
    int localRoute(){return this==OBSIDIAN?0xffecd3ff:color(0xff70f3c7,0xffd8afff);}
    int worldRoute(){return color(0xffffca77,gold);}
    int roughRoute(){return color(0xffeda5ff,0xffff98d4);}
    static void load(Prefs prefs){
        String saved=prefs.values.getProperty("theme");
        palette=OBSIDIAN;
        for(var style:values())if(style.name().equals(saved))palette=style;
    }
    void select(Prefs prefs){
        palette=this;
        prefs.set("theme",name());
    }
}
