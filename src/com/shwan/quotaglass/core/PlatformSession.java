package com.shwan.quotaglass.core;

/** UI-owned commands; restore is local and never initiates a remote query. */
public interface PlatformSession {

    String id();

    String title();

    void login();

    void read();

    void clear();

    void restore();
}
