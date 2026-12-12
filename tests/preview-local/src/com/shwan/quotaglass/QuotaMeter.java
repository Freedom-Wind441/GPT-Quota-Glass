package com.shwan.quotaglass;
class QuotaMeter extends android.view.View {
    final int scope;final boolean unknown;
    QuotaMeter(android.content.Context c,int scope,ThemeColors colors) {
        super(c);if(!c.framed)throw new AssertionError("meter outside snapshot frame");this.scope=scope;unknown=c.unknown;
    }
}
