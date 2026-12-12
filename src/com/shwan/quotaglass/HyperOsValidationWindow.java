package com.shwan.quotaglass;

import java.util.function.BooleanSupplier;

/** Serialized caller supplies a privileged port; no Android or business state. */
final class HyperOsValidationWindow {

    interface Port {

        boolean block() throws Exception;

        boolean restore();

        void pause(long ms) throws InterruptedException;
    }

    static boolean run(Port port, BooleanSupplier current, Runnable publish) {
        boolean accepted = false;
        try {
            if (current.getAsBoolean() && port.block() && current.getAsBoolean()) {
                publish.run();
                port.pause(200);
                accepted = true;
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception failed) {
            accepted = false;
        } finally {
            if (!port.restore()) accepted = false;
        }
        return accepted;
    }
}
