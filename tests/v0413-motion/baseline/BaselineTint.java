package com.shwan.quotaglass;import android.view.View;import android.graphics.Color;final class BaselineTint {enum Role{CARD,THUMB,FLOATING,BUTTON,DESTRUCTIVE,SELECTION}View owner;Role role=Role.SELECTION;ThemeColors colors;BaselineTint(View v){owner=v;colors=new ThemeColors(v.getContext());}float alpha(){return paintOpacity();}
static float opacity(Role role, int mode, boolean white) {
        if (role == Role.DESTRUCTIVE)
            return 1f;
        if (role == Role.BUTTON)
            return mode == 0 ? .82f : .88f;
        if (role == Role.SELECTION)
            return DockAppearance.opacity(mode);
        if (mode == 2)
            return .86f;
        if (mode == 1)
            return .48f;
        return role == Role.CARD
                ? (white ? .62f : .58f)
                : role == Role.THUMB ? .16f : role == Role.FLOATING ? .22f : (white ? .16f : .24f);
    }
private float paintOpacity() {
        int mode = UiStyle.mode(owner.getContext());
        float base = opacity(role, mode, colors.background == Color.WHITE);
        return mode == 0 && role != Role.DESTRUCTIVE
                ? GlassTransparency.opacity(
                        base, UiStyle.transparency(owner.getContext()), role == Role.BUTTON)
                : base;
    }
}