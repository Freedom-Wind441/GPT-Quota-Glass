package com.shwan.quotaglass;

/** Existing protocol ids are stable across Activity recreation and upgrades. */
final class RequestCodes {

    static final int NOTIFICATION_PERMISSION = 9,
            EXPORT_BACKUP = 71,
            IMPORT_BACKUP = 72,
            CLAUDE = 467,
            GEMINI = 482;

    private RequestCodes() {}
}
