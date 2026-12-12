package com.shwan.quotaglass.core;
public class QuotaSnapshot { public enum Error { NONE, NETWORK } public Error error;
    public static class Period { public java.util.OptionalDouble remaining;public java.util.OptionalLong observedAtMillis=java.util.OptionalLong.of(10); }
}
